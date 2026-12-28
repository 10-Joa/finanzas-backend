package com.finanzas.installments.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.installments.application.port.in.MarkInstallmentCommand;
import com.finanzas.installments.application.port.in.MarkInstallmentUseCase;
import com.finanzas.installments.application.port.out.InstallmentPlanRepository;
import com.finanzas.installments.domain.Installment;
import com.finanzas.installments.domain.InstallmentPlan;
import com.finanzas.installments.domain.PaymentKeys;
import com.finanzas.ledger.api.LedgerFacade;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.RequestLanguage;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * El banco cobra la tarjeta entera, con las cuotas dentro. Por eso marcar una cuota no mueve dinero: ya lo movió el pago de
 * la tarjeta. Solo si la cuota trae interés se anota ese interés como un cargo en la tarjeta, igual que hace el banco: sin
 * él, la tarjeta quedaría con más pagado que comprado.
 */
@Service
class MarkInstallmentService implements MarkInstallmentUseCase {

    private static final Logger log = LoggerFactory.getLogger(MarkInstallmentService.class);

    private final InstallmentPlanRepository plans;
    private final LedgerFacade ledger;
    private final WorkspaceToday today;
    private final TransactionRunner tx;
    private final ChangeLog changes;

    MarkInstallmentService(InstallmentPlanRepository plans, LedgerFacade ledger, WorkspaceToday today, TransactionRunner tx, ChangeLog changes) {
        this.plans = plans;
        this.ledger = ledger;
        this.today = today;
        this.tx = tx;
        this.changes = changes;
    }

    @Override
    public Mono<Installment> mark(WorkspaceAccess access, UUID planId, int number, MarkInstallmentCommand command) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return tx.inTransaction(cardPayment(access, command).flatMap(payment ->   // el pago primero: borrarlo bloquea en ese orden
                            plans.findByIdForUpdate(access.workspaceId(), planId)
                                    .switchIfEmpty(Mono.error(() -> new NotFoundException("El plan de cuotas")))
                                    .flatMap(plan -> command.paid() ? pay(access, plan, number, command, payment.orElse(null))
                                            : reopen(access, plan, number))))
                    .doOnSuccess(done -> log.info("Cuota marcada user={} workspace={} plan={} cuota={} estado={}",
                            access.userId().value(), access.workspaceId().value(), planId, number, done.status()));
        });
    }

    private Mono<Installment> pay(WorkspaceAccess access, InstallmentPlan plan, int number, MarkInstallmentCommand command,
                                  RegisteredTransaction payment) {
        Installment installment = plan.payable(number);
        if (payment != null && !plan.cardAccountId().equals(payment.toAccountId())) {
            throw notItsPayment();
        }
        Money actual = command.actualAmount() == null ? installment.estimated()
                : new Money(command.actualAmount(), plan.principal().currency());
        if (!actual.isPositive()) {
            throw new BusinessRuleException("AMOUNT_MUST_BE_POSITIVE", "El monto debe ser mayor que cero");
        }
        return chargeInterest(access, plan, installment, actual.minus(installment.toCard(actual)), payment)
                .flatMap(interest -> save(access, plan.mark(number, actual, payment == null ? null : payment.id(), interest.orElse(null)),
                        number, "PAY"));
    }

    private Mono<Installment> reopen(WorkspaceAccess access, InstallmentPlan plan, int number) {
        Installment before = plan.installment(number);
        if (before.isPending()) {
            return Mono.just(before);
        }
        InstallmentPlan updated = plan.reopen(number);
        return Mono.justOrEmpty(before.interestTransactionId())
                .flatMap(interest -> ledger.deleteTransaction(access, interest))
                .then(Mono.defer(() -> save(access, updated, number, "REOPEN")));
    }

    private Mono<Installment> save(WorkspaceAccess access, InstallmentPlan updated, int number, String action) {
        Installment installment = updated.installment(number);
        Map<String, Object> values = new HashMap<>(Map.of("description", Map.of("after", updated.description()),
                "cardAccountId", Map.of("after", updated.cardAccountId().toString()), "installment", Map.of("after", number)));
        if (installment.actual() != null) {
            values.put("actualAmount", Map.of("after", installment.actual().amount()));
        }
        return plans.savePayment(updated, number)
                .then(Mono.defer(() -> changes.record(access.workspaceId(), access.userId(), "installment_plan", updated.id(), action, values)))
                .thenReturn(installment);
    }

    private Mono<Optional<UUID>> chargeInterest(WorkspaceAccess access, InstallmentPlan plan, Installment installment, Money interest,
                                                RegisteredTransaction payment) {
        if (!interest.isPositive()) {
            return Mono.just(Optional.empty());
        }
        Mono<LocalDate> date = payment == null ? today.in(access.workspaceId()) : Mono.just(payment.date());
        return Mono.zip(date, RequestLanguage.current()).flatMap(found -> PayInstallmentService.interestCategory(ledger, access)
                .flatMap(category -> ledger.registerScheduled(access, new NewTransaction("EXPENSE", found.getT1(), interest.amount(),
                        plan.cardAccountId(), null, null, null, category,
                        PayInstallmentService.interestNote(found.getT2(), PayInstallmentService.label(found.getT2(), plan, installment.number())), null, null, null), PaymentKeys.CHARGE + UUID.randomUUID())))
                .map(charge -> Optional.of(charge.id()));
    }

    /** Solo un pago ya hecho de esta misma tarjeta. Vacío (no null) si no se indicó ninguno. */
    private Mono<Optional<RegisteredTransaction>> cardPayment(WorkspaceAccess access, MarkInstallmentCommand command) {
        if (!command.paid() || command.paymentTransactionId() == null) {
            return Mono.just(Optional.empty());
        }
        return ledger.findTransaction(access, command.paymentTransactionId())
                .filter(t -> "TRANSFER".equals(t.type()) && "POSTED".equals(t.status()))
                .switchIfEmpty(Mono.error(MarkInstallmentService::notItsPayment))
                .flatMap(t -> plans.isPaymentOfOne(access.workspaceId(), t.id()).flatMap(own -> own
                        ? Mono.error(new ValidationException("paymentTransactionId", "Ese pago es de otra cuota. Elige el pago de la tarjeta"))
                        : Mono.just(Optional.of(t))));
    }

    private static ValidationException notItsPayment() {
        return new ValidationException("paymentTransactionId", "No es un pago ya hecho de la tarjeta de esta compra");
    }
}
