package com.finanzas.installments.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.installments.application.port.in.CreatePlanCommand;
import com.finanzas.installments.application.port.in.InstallmentPlansQuery;
import com.finanzas.installments.application.port.in.ManageInstallmentPlansUseCase;
import com.finanzas.installments.application.port.out.InstallmentPlanRepository;
import com.finanzas.installments.domain.InstallmentPlan;
import com.finanzas.installments.domain.InterestType;
import com.finanzas.installments.domain.PlanDraft;
import com.finanzas.ledger.api.AccountInfo;
import com.finanzas.ledger.api.LedgerFacade;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class InstallmentPlansService implements ManageInstallmentPlansUseCase, InstallmentPlansQuery {

    private static final Logger log = LoggerFactory.getLogger(InstallmentPlansService.class);

    private final InstallmentPlanRepository plans;
    private final LedgerFacade ledger;
    private final WorkspaceToday today;
    private final TransactionRunner tx;
    private final Clock clock;
    private final ChangeLog changes;

    InstallmentPlansService(InstallmentPlanRepository plans, LedgerFacade ledger, WorkspaceToday today, TransactionRunner tx,
                            Clock clock, ChangeLog changes) {
        this.plans = plans;
        this.ledger = ledger;
        this.today = today;
        this.tx = tx;
        this.clock = clock;
        this.changes = changes;
    }

    @Override
    public Flux<InstallmentPlan> list(WorkspaceAccess access) {
        return Flux.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return plans.findAll(access.workspaceId());
        });
    }

    @Override
    public Mono<InstallmentPlan> get(WorkspaceAccess access, UUID planId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return plans.findById(access.workspaceId(), planId)
                    .switchIfEmpty(Mono.error(() -> new NotFoundException("El plan de cuotas")));
        });
    }

    @Override
    public Mono<InstallmentPlan> create(WorkspaceAccess access, CreatePlanCommand c) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            if (c.principalAmount() == null) {
                throw new ValidationException("principalAmount", "El monto es obligatorio");
            }
            return tx.inTransaction(plans.count(access.workspaceId()).doOnNext(InstallmentPlan::requireRoom)
                    .then(Mono.defer(() -> card(access, c.cardAccountId()))).flatMap(card -> {
                InstallmentPlan plan = InstallmentPlan.create(access.workspaceId(), new PlanDraft(card.id(), c.description(),
                        new Money(c.principalAmount(), card.currency()), c.installmentsCount(),
                        InterestType.parseOrDefault(c.interestType()), c.annualRate(), c.firstDueDate(),
                        c.estimatedInstallment() == null ? null : new Money(c.estimatedInstallment(), card.currency())));
                return (c.registerPurchase() ? registerPurchase(access, c, plan) : Mono.just(plan))
                        .flatMap(plans::save)
                        .flatMap(saved -> changes.created(access, "installment_plan", saved.id(), saved).thenReturn(saved));
            })).doOnSuccess(saved -> log.info("Plan de cuotas creado user={} workspace={} plan={} cuotas={}",
                    access.userId().value(), access.workspaceId().value(), saved.id(), saved.installments().size()));
        });
    }

    @Override
    public Mono<Void> delete(WorkspaceAccess access, UUID planId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return tx.inTransaction(plans.findByIdForUpdate(access.workspaceId(), planId)
                            .switchIfEmpty(Mono.error(() -> new NotFoundException("El plan de cuotas")))
                            .flatMap(plan -> {
                                plan.requireDeletable();
                                return plans.markDeleted(access.workspaceId(), planId, clock.instant())
                                        .then(Mono.defer(() -> changes.deleted(access, "installment_plan", planId, plan)));
                            }))
                    .doOnSuccess(done -> log.info("Plan de cuotas borrado user={} workspace={} plan={}",
                            access.userId().value(), access.workspaceId().value(), planId));
        });
    }

    private Mono<AccountInfo> card(WorkspaceAccess access, UUID accountId) {
        if (accountId == null) {
            throw new ValidationException("cardAccountId", "La tarjeta es obligatoria");
        }
        return ledger.findAccount(access, accountId)
                .filter(account -> !account.archived())
                .switchIfEmpty(Mono.error(() -> new ValidationException("cardAccountId",
                        "La tarjeta no existe en este espacio o está archivada")))
                .flatMap(account -> account.creditCard() ? Mono.just(account)
                        : Mono.error(new BusinessRuleException("NOT_A_CREDIT_CARD", "Las cuotas van sobre una tarjeta de crédito")));
    }

    private Mono<InstallmentPlan> registerPurchase(WorkspaceAccess access, CreatePlanCommand c, InstallmentPlan plan) {
        return (c.purchaseDate() == null ? today.in(access.workspaceId()) : Mono.just(c.purchaseDate())).flatMap(date -> {
            requireDueAfter(plan, date);
            return ledger.registerTransaction(access, new NewTransaction("EXPENSE", date, plan.principal().amount(), plan.cardAccountId(), null, null,
                    c.exchangeRate(), c.categoryId(), plan.description(), null, null, null), null);
        }).map(purchase -> plan.withPurchase(purchase.id()));
    }

    private static void requireDueAfter(InstallmentPlan plan, LocalDate purchaseDate) {
        if (plan.firstDueDate().isBefore(purchaseDate)) {
            throw new ValidationException("firstDueDate", "La primera cuota no puede vencer antes de la compra");
        }
    }
}
