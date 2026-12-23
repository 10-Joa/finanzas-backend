package com.finanzas.savings.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.savings.domain.GoalProfile;
import com.finanzas.savings.domain.SavingsGoal;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface ManageGoalsUseCase {

    Mono<SavingsGoal> create(WorkspaceAccess access, GoalCommand command);

    Mono<SavingsGoal> update(WorkspaceAccess access, UUID goalId, GoalCommand command);

    Mono<SavingsGoal> updateProfile(WorkspaceAccess access, UUID goalId, GoalProfile profile);

    /** Sus aportes se van con ella; las transferencias reales se conservan como movimientos. */
    Mono<Void> delete(WorkspaceAccess access, UUID goalId);
}
