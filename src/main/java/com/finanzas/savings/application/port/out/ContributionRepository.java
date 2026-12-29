package com.finanzas.savings.application.port.out;

import com.finanzas.savings.domain.Contribution;
import com.finanzas.savings.domain.GoalTotal;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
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

    /** ¿Algún aporte, también borrado, se registró con ese movimiento? */
    Mono<Boolean> existsForTransaction(WorkspaceId workspaceId, UUID transactionId);

    /** Por meta, sin las borradas ni las que no tuvieron aportes. */
    Flux<GoalTotal> totals(WorkspaceId workspaceId, LocalDate from, LocalDate to);

    /** Aportes menos retiros desde esa fecha; 0 si no hay. */
    Mono<BigDecimal> sumSince(WorkspaceId workspaceId, UUID goalId, LocalDate from);

    Mono<Void> markContributionDeleted(WorkspaceId workspaceId, UUID id, Instant at);

    Mono<Void> markDeletedByTransaction(WorkspaceId workspaceId, UUID transactionId, Instant at);

    Mono<Void> markDeletedByGoal(WorkspaceId workspaceId, UUID goalId, Instant at);
}
