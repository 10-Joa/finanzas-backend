package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.domain.CustomAccountType;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Los tipos de cuenta propios del espacio. Consultar: VIEWER; cambiar: EDITOR. */
public interface ManageAccountTypesUseCase {

    Flux<CustomAccountType> list(WorkspaceAccess access);

    /** 422 ACCOUNT_TYPE_NAME_TAKEN si ya hay uno con ese nombre o es el de un tipo que trae la app. */
    Mono<CustomAccountType> create(WorkspaceAccess access, String name);

    Mono<CustomAccountType> rename(WorkspaceAccess access, UUID typeId, String name);

    /** 409 ACCOUNT_TYPE_IN_USE si lo tiene alguna cuenta, también archivada. */
    Mono<Void> delete(WorkspaceAccess access, UUID typeId);
}
