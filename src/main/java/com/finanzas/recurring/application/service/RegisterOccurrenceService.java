package com.finanzas.recurring.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.ledger.api.LedgerFacade;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.recurring.application.port.in.RegisterOccurrenceCommand;
import com.finanzas.recurring.application.port.in.RegisterOccurrenceUseCase;
import com.finanzas.recurring.application.port.out.RecurringRuleRepository;
import com.finanzas.recurring.domain.RecurringRule;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * El movimiento lleva la misma clave que usaría el job ({@link RecurringRule#idempotencyKey()}): aunque los dos coincidan,
 * ese mes queda registrado una sola vez.
 */
@Service
class RegisterOccurrenceService implements RegisterOccurrenceUseCase {

    private static final Logger log = LoggerFactory.getLogger(RegisterOccurrenceService.class);

    private final RecurringRuleRepository rules;
    private final LedgerFacade ledger;
    private final WorkspaceSettingsProvider settings;
    private final Clock clock;
    private final ChangeLog changes;
    private final TransactionRunner tx;

    RegisterOccurrenceService(RecurringRuleRepository rules, LedgerFacade ledger, WorkspaceSettingsProvider settings, Clock clock,
                              ChangeLog changes, TransactionRunner tx) {
        this.rules = rules;
        this.ledger = ledger;
        this.settings = settings;
        this.clock = clock;
        this.changes = changes;
        this.tx = tx;
    }

    @Override
    public Mono<RecurringRule> register(WorkspaceAccess access, UUID ruleId, RegisterOccurrenceCommand command) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            if (command.dueDate() == null) {
                throw new ValidationException("dueDate", "Indica qué fecha de la regla se registra");
            }
            return date(access, command).flatMap(date -> tx.inTransaction(rules.findByIdForUpdate(access.workspaceId(), ruleId)
                            .switchIfEmpty(Mono.error(() -> new NotFoundException("La regla recurrente")))
                            .flatMap(rule -> registerLocked(access, rule, command, date))))
                    .doOnSuccess(saved -> log.info("Regla recurrente registrada a mano user={} workspace={} regla={} próxima={}",
                            access.userId().value(), access.workspaceId().value(), ruleId, saved.nextRun()));
        });
    }

    private Mono<RecurringRule> registerLocked(WorkspaceAccess access, RecurringRule rule, RegisterOccurrenceCommand command,
                                               LocalDate date) {
        if (!command.dueDate().equals(rule.nextRun())) {
            return Mono.error(notPending());
        }
        RecurringRule next = rule.advanced();
        NewTransaction movement = new NewTransaction(rule.type().name(), date,
                command.amount() == null ? rule.amount() : command.amount(),
                command.accountId() == null ? rule.accountId() : command.accountId(), null, null, command.exchangeRate(),
                rule.categoryId(), rule.name(), null, null, "POSTED");
        return ledger.registerScheduled(access, movement, rule.idempotencyKey())
                // El job ya registró ese mes y aún no movió la regla.
                .onErrorMap(ConflictException.class, error -> "IDEMPOTENCY_KEY_REUSED".equals(error.code()) ? notPending() : error)
                .flatMap(saved -> rules.advance(rule, next.pending())
                        .then(Mono.defer(() -> record(access, rule, command, saved)))
                        .thenReturn(next));
    }

    private Mono<Void> record(WorkspaceAccess access, RecurringRule rule, RegisterOccurrenceCommand command,
                              RegisteredTransaction saved) {
        return changes.record(access.workspaceId(), access.userId(), "recurring_rule", rule.id(), "REGISTER",
                Map.of("dueDate", Map.of("after", command.dueDate().toString()),
                        "transactionId", Map.of("after", saved.id().toString())));
    }

    private Mono<LocalDate> date(WorkspaceAccess access, RegisterOccurrenceCommand command) {
        return command.date() != null ? Mono.just(command.date())
                : settings.find(access.workspaceId())
                        .switchIfEmpty(Mono.error(() -> new NotFoundException("El espacio")))
                        .map(ws -> clock.instant().atZone(ws.timezone()).toLocalDate());
    }

    private static ConflictException notPending() {
        return new ConflictException("OCCURRENCE_NOT_PENDING",
                "Esa fecha ya se registró, o la regla cambió, está en pausa o terminó");
    }
}
