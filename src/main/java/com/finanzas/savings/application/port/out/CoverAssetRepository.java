package com.finanzas.savings.application.port.out;

import com.finanzas.savings.domain.CoverAsset;
import com.finanzas.savings.domain.SavingsGoal;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Las fotos de las metas. Para guardarlas fuera de la base de datos bastaría otro adaptador de este puerto. */
public interface CoverAssetRepository {

    Mono<CoverAsset> findCover(WorkspaceId workspaceId, UUID goalId);

    /** Lo que ocupan las fotos del espacio, sin contar la de {@code goal}. Una subida a la vez por espacio hasta el final de la transacción. */
    Mono<Long> sizeOfOthers(SavingsGoal goal);

    /** Guarda la foto, la pone en la meta y borra la que tenía {@code goal}. Debe ir dentro de una transacción. */
    Mono<Void> replace(SavingsGoal goal, CoverAsset cover);

    /** Quita la foto de la meta y la borra. Debe ir dentro de una transacción. */
    Mono<Void> remove(SavingsGoal goal);
}
