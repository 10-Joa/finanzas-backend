package com.finanzas.shared.application;

import io.micrometer.context.ContextRegistry;
import org.slf4j.MDC;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Hooks;

/** Constantes del X-Request-Id y propagación del id a los logs (MDC) en WebFlux. */
public final class RequestIdContext {

    public static final String HEADER = "X-Request-Id";
    /** Clave en el exchange, en el contexto de Reactor y en el MDC. */
    public static final String KEY = "requestId";
    /** Atributos del exchange (log de acceso) y, con el mismo nombre, claves del contexto de Reactor y del MDC. */
    public static final String USER_ID_ATTR = "userId";
    public static final String WORKSPACE_ID_ATTR = "workspaceId";

    private static boolean installed;

    private RequestIdContext() {
    }

    /** Llamar una sola vez, antes de SpringApplication.run. */
    public static synchronized void installMdcPropagation() {
        if (installed) {
            return;
        }
        ContextRegistry registry = ContextRegistry.getInstance();
        registry.registerThreadLocalAccessor(KEY, () -> MDC.get(KEY), value -> MDC.put(KEY, value), () -> MDC.remove(KEY));
        // El filtro del espacio escribe estas claves en el contexto de Reactor; así llegan al MDC (logs y eventos).
        registry.registerThreadLocalAccessor(USER_ID_ATTR, () -> MDC.get(USER_ID_ATTR),
                value -> MDC.put(USER_ID_ATTR, value), () -> MDC.remove(USER_ID_ATTR));
        registry.registerThreadLocalAccessor(WORKSPACE_ID_ATTR, () -> MDC.get(WORKSPACE_ID_ATTR),
                value -> MDC.put(WORKSPACE_ID_ATTR, value), () -> MDC.remove(WORKSPACE_ID_ATTR));
        Hooks.enableAutomaticContextPropagation();
        installed = true;
    }

    public static String from(ServerWebExchange exchange) {
        return exchange.getAttribute(KEY);
    }
}
