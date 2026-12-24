package com.finanzas.ledger.support;

import com.finanzas.ledger.application.port.out.ExchangeRateRepository;
import com.finanzas.ledger.domain.ExchangeRate;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public class InMemoryExchangeRateRepository implements ExchangeRateRepository {

    private final List<ExchangeRate> saved = new ArrayList<>();
    private final Map<ExchangeRate, WorkspaceId> owner = new HashMap<>();

    public List<ExchangeRate> all() {
        return saved;
    }

    private static final Comparator<ExchangeRate> NEWEST_MANUAL_FIRST = Comparator.comparing(ExchangeRate::date).reversed()
            .thenComparing((ExchangeRate r) -> r.source() == ExchangeRate.Source.MANUAL ? 0 : 1);

    @Override
    public Mono<ExchangeRate> save(WorkspaceId workspaceId, ExchangeRate rate) {
        boolean duplicate = saved.stream().anyMatch(r -> owner.get(r).equals(workspaceId) && r.from().equals(rate.from())
                && r.to().equals(rate.to()) && r.date().equals(rate.date()) && r.source() == rate.source());
        if (duplicate) {
            return Mono.error(new DuplicateKeyException("ux_rates"));
        }
        saved.add(rate);
        owner.put(rate, workspaceId);
        return Mono.just(rate);
    }

    @Override
    public Mono<ExchangeRate> upsert(WorkspaceId workspaceId, ExchangeRate rate) {
        ExchangeRate same = saved.stream().filter(r -> owner.get(r).equals(workspaceId) && r.from().equals(rate.from())
                && r.to().equals(rate.to()) && r.date().equals(rate.date()) && r.source() == rate.source()).findFirst().orElse(null);
        if (same == null) {
            return save(workspaceId, rate);
        }
        saved.remove(same);
        return save(workspaceId, new ExchangeRate(same.id(), rate.from(), rate.to(), rate.date(), rate.rate(), rate.source()));
    }

    @Override
    public Mono<ExchangeRate> findLatest(WorkspaceId workspaceId, Currency from, Currency to, LocalDate onOrBefore) {
        return Mono.justOrEmpty(saved.stream()
                .filter(r -> owner.get(r).equals(workspaceId) && r.from().equals(from) && r.to().equals(to) && !r.date().isAfter(onOrBefore))
                .min(NEWEST_MANUAL_FIRST));
    }

    @Override
    public Flux<ExchangeRate> list(WorkspaceId workspaceId, Currency from, Currency to) {
        return Flux.fromIterable(saved.stream()
                .filter(r -> owner.get(r).equals(workspaceId) && (from == null || r.from().equals(from)) && (to == null || r.to().equals(to)))
                .sorted(NEWEST_MANUAL_FIRST).toList());
    }
}
