package com.finanzas.recurring.support;

import com.finanzas.recurring.application.port.out.RecurringRuleRepository;
import com.finanzas.recurring.domain.RecurringRule;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public class InMemoryRecurringRuleRepository implements RecurringRuleRepository {

    private final Map<UUID, RecurringRule> rules = new LinkedHashMap<>();
    private List<RecurringRule> stale;
    /** El próximo avance falla: el proceso se cortó justo después de registrar el movimiento. */
    public boolean failNextAdvance;

    public RecurringRule get(UUID id) {
        return rules.get(id);
    }

    /** La próxima búsqueda devuelve lo que hay AHORA, aunque cambie después: como otra instancia que leyó antes. */
    public void freezeNextFindDue() {
        stale = new ArrayList<>(rules.values());
    }

    @Override
    public Mono<RecurringRule> save(RecurringRule rule) {
        rules.put(rule.id(), rule);
        return Mono.just(rule);
    }

    @Override
    public Mono<RecurringRule> update(RecurringRule rule) {
        return save(rule);
    }

    @Override
    public Mono<RecurringRule> findById(WorkspaceId workspaceId, UUID id) {
        return Mono.justOrEmpty(rules.get(id)).filter(r -> r.workspaceId().equals(workspaceId));
    }

    @Override
    public Mono<RecurringRule> findByIdForUpdate(WorkspaceId workspaceId, UUID id) {
        return findById(workspaceId, id);
    }

    @Override
    public Flux<RecurringRule> findAll(WorkspaceId workspaceId) {
        return Flux.fromIterable(rules.values()).filter(r -> r.workspaceId().equals(workspaceId));
    }

    @Override
    public Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at) {
        rules.remove(id);
        return Mono.empty();
    }

    @Override
    public Mono<Long> count(WorkspaceId workspaceId) {
        return findAll(workspaceId).count();
    }

    @Override
    public Flux<WorkspaceId> findWorkspacesWithDue(LocalDate limit, WorkspaceId after, int max) {
        return Flux.fromStream(() -> (stale != null ? stale : rules.values()).stream().filter(r -> r.isDue(limit)).map(RecurringRule::workspaceId).distinct()
                .filter(ws -> after == null || ws.value().toString().compareTo(after.value().toString()) > 0)
                .sorted(Comparator.comparing(ws -> ws.value().toString())).limit(max));
    }

    @Override
    public Flux<RecurringRule> findDue(WorkspaceId workspaceId, LocalDate limit, int max) {
        List<RecurringRule> source = stale != null ? stale : new ArrayList<>(rules.values());
        stale = null;
        return Flux.fromIterable(source).filter(r -> r.workspaceId().equals(workspaceId) && r.isDue(limit)).take(max);
    }

    @Override
    public Mono<Boolean> advance(RecurringRule from, LocalDate newPending) {
        if (failNextAdvance) {
            failNextAdvance = false;
            return Mono.error(new IllegalStateException("se cortó la conexión"));
        }
        RecurringRule current = rules.get(from.id());
        if (current == null || !current.active() || !current.pending().equals(from.pending())) {
            return Mono.just(false);
        }
        rules.put(from.id(), new RecurringRule(current.id(), current.workspaceId(), current.name(), current.type(),
                current.amount(), current.estimated(), current.accountId(), current.categoryId(), current.dayOfMonth(),
                current.dayOfWeek(), current.startDate(), current.endDate(), current.active(), newPending));
        return Mono.just(true);
    }

    @Override
    public Mono<Boolean> existsRunningWithAccount(WorkspaceId workspaceId, UUID accountId) {
        return findAll(workspaceId).any(r -> r.nextRun() != null && r.accountId().equals(accountId));
    }

    @Override
    public Mono<Boolean> existsWithCategory(WorkspaceId workspaceId, UUID categoryId) {
        return findAll(workspaceId).any(r -> r.categoryId().equals(categoryId));
    }
}
