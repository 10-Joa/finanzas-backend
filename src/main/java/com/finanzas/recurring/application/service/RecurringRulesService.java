package com.finanzas.recurring.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.ledger.api.LedgerFacade;
import com.finanzas.ledger.api.ScheduledData;
import com.finanzas.recurring.application.port.in.ListRecurringRulesQuery;
import com.finanzas.recurring.application.port.in.ManageRecurringRulesUseCase;
import com.finanzas.recurring.application.port.in.RecurringRuleCommand;
import com.finanzas.recurring.application.port.out.RecurringRuleRepository;
import com.finanzas.recurring.domain.RecurringRule;
import com.finanzas.recurring.domain.RuleDraft;
import com.finanzas.recurring.domain.RuleType;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class RecurringRulesService implements ManageRecurringRulesUseCase, ListRecurringRulesQuery {

    private static final Logger log = LoggerFactory.getLogger(RecurringRulesService.class);

    private final RecurringRuleRepository rules;
    private final LedgerFacade ledger;
    private final WorkspaceSettingsProvider settings;
    private final Clock clock;
    private final ChangeLog changes;
    private final TransactionRunner tx;

    RecurringRulesService(RecurringRuleRepository rules, LedgerFacade ledger, WorkspaceSettingsProvider settings, Clock clock, ChangeLog changes,
                          TransactionRunner tx) {
        this.rules = rules;
        this.ledger = ledger;
        this.settings = settings;
        this.clock = clock;
        this.changes = changes;
        this.tx = tx;
    }

    @Override
    public Flux<RecurringRule> list(WorkspaceAccess access) {
        return Mono.defer(() -> Mono.just(RoleGuard.require(access, WorkspaceRole.VIEWER)))
                .flatMapMany(allowed -> rules.findAll(access.workspaceId()));
    }

    @Override
    public Mono<RecurringRule> create(WorkspaceAccess access, RecurringRuleCommand command) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            RuleDraft draft = draft(command, false, true);
            return today(access).flatMap(today -> {
                RecurringRule rule = RecurringRule.create(access.workspaceId(), draft, today);
                return tx.inTransaction(rules.count(access.workspaceId()).doOnNext(RecurringRule::requireRoom)
                        .then(Mono.defer(() -> ledger.checkReferences(access, rule.type().name(), rule.accountId(), rule.categoryId(), null)))
                        .then(Mono.defer(() -> rules.save(rule)))
                        .flatMap(saved -> changes.created(access, "recurring_rule", saved.id(), saved).thenReturn(saved)));
            }).doOnSuccess(saved -> log.info("Regla recurrente creada user={} workspace={} regla={} próxima={}",
                    access.userId().value(), access.workspaceId().value(), saved.id(), saved.nextRun()));
        });
    }

    @Override
    public Mono<RecurringRule> update(WorkspaceAccess access, UUID ruleId, RecurringRuleCommand command) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return tx.inTransaction(load(access, ruleId).flatMap(current -> today(access).flatMap(today -> {
                RecurringRule revised = current.revise(draft(command, current.estimated(), current.active()), today);
                return ledger.checkReferences(access, revised.type().name(), revised.accountId(), revised.categoryId(),
                                current.categoryId())
                        .then(Mono.defer(() -> rules.update(revised)))
                        .flatMap(saved -> ledger.updateScheduled(access, saved.keyPrefix(), scheduled(current), scheduled(saved))
                                .then(Mono.defer(() -> changes.updated(access, "recurring_rule", ruleId, current, saved)))
                                .thenReturn(saved));
            }))).doOnSuccess(saved -> log.info("Regla recurrente actualizada user={} workspace={} regla={} próxima={}",
                    access.userId().value(), access.workspaceId().value(), ruleId, saved.nextRun()));
        });
    }

    @Override
    public Mono<Void> delete(WorkspaceAccess access, UUID ruleId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return tx.inTransaction(load(access, ruleId)
                    .flatMap(rule -> rules.markDeleted(access.workspaceId(), ruleId, clock.instant())
                            .then(Mono.defer(() -> changes.deleted(access, "recurring_rule", ruleId, rule)))))
                    .doOnSuccess(done -> log.info("Regla recurrente borrada user={} workspace={} regla={}",
                            access.userId().value(), access.workspaceId().value(), ruleId));
        });
    }

    private static ScheduledData scheduled(RecurringRule rule) {
        return new ScheduledData(rule.type().name(), rule.amount(), rule.accountId(), rule.categoryId(), rule.name());
    }

    private Mono<RecurringRule> load(WorkspaceAccess access, UUID ruleId) {
        return rules.findByIdForUpdate(access.workspaceId(), ruleId)
                .switchIfEmpty(Mono.error(() -> new NotFoundException("La regla recurrente")));
    }

    private Mono<LocalDate> today(WorkspaceAccess access) {
        return settings.find(access.workspaceId())
                .switchIfEmpty(Mono.error(() -> new NotFoundException("El espacio")))
                .map(ws -> clock.instant().atZone(ws.timezone()).toLocalDate());
    }

    private static RuleDraft draft(RecurringRuleCommand c, boolean defaultEstimated, boolean defaultActive) {
        if (c.accountId() == null) {
            throw new ValidationException("accountId", "La cuenta es obligatoria");
        }
        if (c.categoryId() == null) {
            throw new ValidationException("categoryId", "La categoría es obligatoria");
        }
        return new RuleDraft(c.name(), RuleType.parse(c.type()), c.amount(),
                c.estimated() == null ? defaultEstimated : c.estimated(), c.accountId(), c.categoryId(), c.dayOfMonth(),
                weekday(c.dayOfWeek()), c.startDate(), c.endDate(), c.active() == null ? defaultActive : c.active());
    }

    private static DayOfWeek weekday(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return DayOfWeek.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ValidationException("dayOfWeek", "El día de la semana no es válido");
        }
    }
}
