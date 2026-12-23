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

    /** Solo un aporte de seguimiento; el que movió dinero se borra con su movimiento. */
    Mono<Void> delete(WorkspaceAccess access, UUID goalId, UUID contributionId);
}
