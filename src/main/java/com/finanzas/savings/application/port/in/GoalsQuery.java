package com.finanzas.savings.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.savings.domain.SavingsGoal;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface GoalsQuery {

    /** Por prioridad (1 primero, 0 al final) y luego por creación; {@code status} opcional. */
    Flux<SavingsGoal> list(WorkspaceAccess access, String status);

    Mono<SavingsGoal> get(WorkspaceAccess access, UUID goalId);

    Mono<SavingsOverview> overview(WorkspaceAccess access);
}
