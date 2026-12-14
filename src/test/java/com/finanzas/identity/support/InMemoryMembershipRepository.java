package com.finanzas.identity.support;

import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.domain.Membership;
import java.util.ArrayList;
import java.util.List;
import reactor.core.publisher.Mono;

public class InMemoryMembershipRepository implements MembershipRepository {

    private final List<Membership> saved = new ArrayList<>();

    public List<Membership> all() {
        return saved;
    }

    @Override
    public Mono<Membership> save(Membership membership) {
        saved.add(membership);
        return Mono.just(membership);
    }
}
