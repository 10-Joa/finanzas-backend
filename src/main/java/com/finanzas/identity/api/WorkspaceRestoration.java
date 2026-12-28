package com.finanzas.identity.api;

import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.Map;
import reactor.core.publisher.Mono;

/** Crear un espacio a partir de una copia de seguridad y, si se pide, retirar el que sustituye. */
public interface WorkspaceRestoration {

    /** Exige ser el dueño y la contraseña. Va antes de la transacción: comprobarla es lento. */
    Mono<Void> confirmReplacement(UserId owner, WorkspaceId replaced, String password);

    /**
     * Dentro de la transacción de la carga. {@code settings} viene de un archivo: se valida igual que al crear un espacio a
     * mano. {@code name}: null conserva el de la copia. {@code replaces}: si sustituye a otro, cabe aunque ya tenga el máximo.
     */
    Mono<RestoredWorkspace> create(UserId owner, Map<?, ?> settings, String name, boolean replaces);

    /** Dentro de la misma transacción: el espacio queda por eliminarse, con los días de siempre para arrepentirse. */
    Mono<Void> retire(UserId owner, WorkspaceId replaced);

    record RestoredWorkspace(WorkspaceAccess access, String name) {
    }
}
