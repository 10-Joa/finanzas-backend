package com.finanzas.savings.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.savings.domain.CoverAsset;
import com.finanzas.savings.domain.SavingsGoal;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface GoalCoverUseCase {

    /** Reemplaza la foto anterior. {@code content} solo se lee si la persona puede editar la meta. */
    Mono<SavingsGoal> upload(WorkspaceAccess access, UUID goalId, Mono<byte[]> content);

    /** Deja la meta sin foto. */
    Mono<Void> remove(WorkspaceAccess access, UUID goalId);

    Mono<CoverAsset> download(WorkspaceAccess access, UUID goalId);
}
