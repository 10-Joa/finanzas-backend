package com.finanzas.projects.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.ledger.api.LedgerFacade;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.projects.application.port.in.PaymentPlanCommand;
import com.finanzas.projects.application.port.in.ProjectPaymentCommand;
import com.finanzas.projects.application.port.in.ProjectPaymentsUseCase;
import com.finanzas.projects.application.port.out.ProjectRepository;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class ProjectPaymentsService implements ProjectPaymentsUseCase {

    static final int MAX_PAYMENTS = 60;

    private final ProjectRepository projects;
    private final LedgerFacade ledger;
    private final WorkspaceSettingsProvider settings;
    private final TransactionRunner tx;
    private final Clock clock;

    ProjectPaymentsService(ProjectRepository projects, LedgerFacade ledger, WorkspaceSettingsProvider settings,
                           TransactionRunner tx, Clock clock) {
        this.projects = projects;
        this.ledger = ledger;
        this.settings = settings;
        this.tx = tx;
        this.clock = clock;
    }

    /**
     * Sin transacción propia: es un solo movimiento y ledger ya lo guarda en la suya. Con una por fuera, el reintento
     * simultáneo con la misma Idempotency-Key no podría leer el movimiento original después del rechazo del índice único.
     */
    @Override
    public Mono<RegisteredTransaction> pay(WorkspaceAccess access, UUID projectId, ProjectPaymentCommand c, String idempotencyKey) {
        return payable(access, projectId, c.projectItemId()).then(Mono.defer(() -> category(access)))
                .flatMap(category -> date(access, c.date(), idempotencyKey).flatMap(date -> ledger.registerScheduled(access,
                        expense(date, c.amount(), c.accountId(), category, c.note(), projectId, c.projectItemId(), c.status(), c.exchangeRate()),
                        idempotencyKey)));
    }

    @Override
    public Flux<RegisteredTransaction> schedule(WorkspaceAccess access, UUID projectId, PaymentPlanCommand c) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            if (c.payments() == null || c.payments().isEmpty() || c.payments().size() > MAX_PAYMENTS) {
                throw new ValidationException("payments", "Indica entre 1 y " + MAX_PAYMENTS + " pagos");
            }
            return tx.inTransaction(payable(access, projectId, c.projectItemId()).then(Mono.defer(() -> category(access)))
                    .flatMap(category -> Flux.fromIterable(c.payments())
                            .concatMap(p -> ledger.registerScheduled(access, expense(p.date(), p.amount(), c.accountId(), category,
                                    null, projectId, c.projectItemId(), "PLANNED", c.exchangeRate()), null))
                            .collectList()));
        }).flatMapIterable(Function.identity());
    }

    private Mono<Void> payable(WorkspaceAccess access, UUID projectId, UUID itemId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return projects.findById(access.workspaceId(), projectId)
                    .switchIfEmpty(Mono.error(() -> new NotFoundException("El proyecto")))
                    .flatMap(project -> itemId == null ? Mono.just(true)
                            : projects.findItems(access.workspaceId(), projectId).any(item -> item.id().equals(itemId)))
                    .flatMap(ok -> ok ? Mono.empty()
                            : Mono.error(new BusinessRuleException("ITEM_NOT_IN_PROJECT", "El trabajo no pertenece al proyecto")));
        });
    }

    private Mono<UUID> category(WorkspaceAccess access) {
        return ledger.expenseCategoryNamed(access, "Proyectos", "Projects");
    }

    /** Sin fecha es hoy; en un reintento, la del primer envío: si no, al día siguiente parecería otro pago con la misma clave. */
    private Mono<LocalDate> date(WorkspaceAccess access, LocalDate given, String idempotencyKey) {
        return given != null ? Mono.just(given)
                : ledger.findByIdempotencyKey(access, idempotencyKey).map(RegisteredTransaction::date).switchIfEmpty(Mono.defer(() -> today(access)));
    }

    private Mono<LocalDate> today(WorkspaceAccess access) {
        return settings.find(access.workspaceId())
                .switchIfEmpty(Mono.error(() -> new NotFoundException("El espacio")))
                .map(ws -> clock.instant().atZone(ws.timezone()).toLocalDate());
    }

    private static NewTransaction expense(LocalDate date, BigDecimal amount, UUID accountId, UUID category, String note,
                                          UUID projectId, UUID itemId, String status, BigDecimal exchangeRate) {
        return new NewTransaction("EXPENSE", date, amount, accountId, null, null, exchangeRate, category, note, projectId, itemId, status);
    }
}
