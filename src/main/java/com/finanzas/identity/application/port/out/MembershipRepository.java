package com.finanzas.identity.application.port.out;

import com.finanzas.identity.domain.Membership;
import reactor.core.publisher.Mono;

public interface MembershipRepository {

    Mono<Membership> save(Membership membership);
}
