package com.finanzas.ledger.application.port.out;

import com.finanzas.ledger.domain.CustomAccountType;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Los tipos de cuenta propios. Toda consulta lleva el espacio; un tipo borrado no existe. */
public interface AccountTypeRepository {

    Mono<CustomAccountType> save(CustomAccountType type);

    Mono<CustomAccountType> update(CustomAccountType type);

    /** Por nombre. */
    Flux<CustomAccountType> findAll(WorkspaceId workspaceId);

    /** Hasta terminar la transacción nadie puede borrarlo: para ponérselo a una cuenta. */
    Mono<CustomAccountType> findByIdForShare(WorkspaceId workspaceId, UUID id);

    /** Hasta terminar la transacción nadie puede ponérselo a una cuenta: para cambiarlo o borrarlo. */
    Mono<CustomAccountType> findByIdForUpdate(WorkspaceId workspaceId, UUID id);

    /** ¿Hay otro con ese nombre, sin distinguir mayúsculas? */
    Mono<Boolean> existsLike(CustomAccountType type);

    /** ¿Lo tiene alguna cuenta no borrada? Las archivadas cuentan: se pueden reactivar. */
    Mono<Boolean> isInUse(WorkspaceId workspaceId, UUID id);

    /** Borrado lógico. */
    Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at);
}
