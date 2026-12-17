package com.finanzas.shared.web;

import com.finanzas.identity.api.WorkspaceAccess;
import org.springframework.core.MethodParameter;
import org.springframework.web.reactive.BindingContext;
import org.springframework.web.reactive.result.method.SyncHandlerMethodArgumentResolver;
import org.springframework.web.server.ServerWebExchange;

/** Entrega a los controladores el WorkspaceAccess del filtro cuando el parámetro lleva {@link CurrentWorkspace}. */
public class CurrentWorkspaceArgumentResolver implements SyncHandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentWorkspace.class)
                && WorkspaceAccess.class.equals(parameter.getParameterType());
    }

    @Override
    public Object resolveArgumentValue(MethodParameter parameter, BindingContext context, ServerWebExchange exchange) {
        WorkspaceAccess access = WorkspaceAccessContext.from(exchange);
        if (access == null) {
            // Un endpoint de negocio que no pasó por el filtro: error de programación, no del cliente.
            throw new IllegalStateException("@CurrentWorkspace usado en una ruta que no pasa por WorkspaceResolverFilter");
        }
        return access;
    }
}
