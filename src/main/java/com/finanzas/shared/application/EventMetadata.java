package com.finanzas.shared.application;

import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.shared.web.RequestIdContext;
import org.slf4j.MDC;
import reactor.util.context.Context;

/**
 * Quién y en qué petición ocurrió algo: el requestId, la persona (userId) y el espacio (workspaceId). Salen del contexto
 * de Reactor, que la propagación automática copia al MDC mientras corre el código de la petición. Los oyentes de eventos
 * de dominio corren en ese mismo hilo, así que pueden leerlos con {@link #current()} (por ejemplo, el módulo de
 * auditoría los guarda junto a cada cambio sin que quien publica el evento tenga que pasarlos). Cualquier campo puede
 * ser null (arranque, tareas programadas, rutas sin espacio).
 */
public record EventMetadata(String requestId, String userId, String workspaceId) {

    public static EventMetadata current() {
        return new EventMetadata(MDC.get(RequestIdContext.KEY), MDC.get(RequestIdContext.USER_ID_ATTR),
                MDC.get(RequestIdContext.WORKSPACE_ID_ATTR));
    }

    /** Para lo que ocurre sin petición (tareas programadas): deja en el contexto a nombre de quién y en qué espacio se actúa. */
    public static Context write(Context context, UserId userId, WorkspaceId workspaceId) {
        return context.put(RequestIdContext.USER_ID_ATTR, userId.value().toString())
                .put(RequestIdContext.WORKSPACE_ID_ATTR, workspaceId.value().toString());
    }
}
