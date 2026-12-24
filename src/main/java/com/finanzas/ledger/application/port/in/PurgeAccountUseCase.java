package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Borrar una cuenta con todos sus movimientos, activa o archivada: su nombre queda libre. */
public interface PurgeAccountUseCase {

    /** Lo que cambiaría, sin tocar nada. Rol mínimo: EDITOR. */
    Mono<AccountDeletionPreview> preview(WorkspaceAccess access, UUID accountId);

    /** O se borra todo o nada. Rol: OWNER. Si la usan recurrentes, cuotas o metas activos: 409 ACCOUNT_IN_USE. */
    Mono<Void> purge(WorkspaceAccess access, UUID accountId);
}
