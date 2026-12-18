package com.finanzas.ledger.support;

import com.finanzas.ledger.application.port.out.CardStatementRepository;
import com.finanzas.ledger.domain.CardStatement;
import com.finanzas.ledger.domain.StatementPeriod;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public class InMemoryCardStatementRepository implements CardStatementRepository {

    private final List<CardStatement> saved = new ArrayList<>();

    public List<CardStatement> all() {
        return saved;
    }

    /** Deja un estado ya existente (por ejemplo, uno marcado como pagado). */
    public void preload(CardStatement statement) {
        saved.add(statement);
    }

    @Override
    public Flux<CardStatement> findByAccount(WorkspaceId workspaceId, UUID accountId) {
        return Flux.fromIterable(saved.stream().filter(s -> s.accountId().equals(accountId))
                .sorted(Comparator.comparing((CardStatement s) -> s.period().value()).reversed()).toList());
    }

    @Override
    public Mono<CardStatement> find(WorkspaceId workspaceId, UUID accountId, StatementPeriod period) {
        return Mono.justOrEmpty(saved.stream()
                .filter(s -> s.accountId().equals(accountId) && s.period().equals(period)).findFirst());
    }

    @Override
    public Mono<CardStatement> upsert(WorkspaceId workspaceId, CardStatement statement) {
        saved.removeIf(s -> s.accountId().equals(statement.accountId()) && s.period().equals(statement.period()));
        saved.add(statement);
        return Mono.just(statement);
    }
}
