package com.finanzas.shared.web;

import io.micrometer.context.ContextRegistry;
import org.slf4j.MDC;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Hooks;

/** Constantes del X-Request-Id y propagación del id a los logs (MDC) en WebFlux. */
public final class RequestIdContext {

    public static final String HEADER = "X-Request-Id";
    /** Clave en el exchange, en el contexto de Reactor y en el MDC. */
    public static final String KEY = "requestId";
    /** Atributos que los filtros de seguridad y de espacio rellenarán más adelante (para el log de acceso). */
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
        ContextRegistry.getInstance().registerThreadLocalAccessor(
                KEY, () -> MDC.get(KEY), value -> MDC.put(KEY, value), () -> MDC.remove(KEY));
        Hooks.enableAutomaticContextPropagation();
        installed = true;
    }

    public static String from(ServerWebExchange exchange) {
        return exchange.getAttribute(KEY);
    }
}
