package com.finanzas.shared.web;

import com.finanzas.identity.api.WorkspaceAccess;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** Dónde deja el filtro el espacio activo: en los atributos del exchange y en el contexto de Reactor. */
public final class WorkspaceAccessContext {

    /** Clave en los atributos del exchange. En el contexto de Reactor la clave es la clase WorkspaceAccess. */
    public static final String ATTR = "workspaceAccess";

    private WorkspaceAccessContext() {
    }

    public static WorkspaceAccess from(ServerWebExchange exchange) {
        return exchange.getAttribute(ATTR);
    }

    /** Para código que no recibe el acceso por parámetro: lo lee del contexto de Reactor. */
    public static Mono<WorkspaceAccess> current() {
        return Mono.deferContextual(ctx -> ctx.hasKey(WorkspaceAccess.class)
                ? Mono.just(ctx.<WorkspaceAccess>get(WorkspaceAccess.class))
                : Mono.error(new IllegalStateException("No hay espacio activo: la ruta no pasó por el filtro de X-Workspace-Id")));
    }
}
