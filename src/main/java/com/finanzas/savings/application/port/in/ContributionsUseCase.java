package com.finanzas.savings.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.savings.domain.Contribution;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ContributionsUseCase {

    /** Del más reciente al más antiguo. */
    Flux<Contribution> list(WorkspaceAccess access, UUID goalId);

    Mono<Contribution> add(WorkspaceAccess access, UUID goalId, ContributionCommand command, String idempotencyKey);
}
