package com.finanzas.savings.application.port.out;

import com.finanzas.savings.domain.Contribution;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ContributionRepository {

    Mono<Contribution> save(WorkspaceId workspaceId, Contribution contribution);

    /** Guarda la fecha y el monto corregidos. */
    Mono<Void> update(WorkspaceId workspaceId, Contribution contribution);

    Flux<Contribution> findByGoal(WorkspaceId workspaceId, UUID goalId);

    /** También la borrada: su clave de idempotencia sigue usada. */
    Mono<Contribution> findAnyById(WorkspaceId workspaceId, UUID id);

    Mono<Contribution> findByTransaction(WorkspaceId workspaceId, UUID transactionId);

    Mono<Void> markDeletedByTransaction(WorkspaceId workspaceId, UUID transactionId, Instant at);

    Mono<Void> markDeletedByGoal(WorkspaceId workspaceId, UUID goalId, Instant at);
}
