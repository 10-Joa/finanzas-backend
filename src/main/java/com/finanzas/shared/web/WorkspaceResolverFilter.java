package com.finanzas.shared.web;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceAccessResolver;
import com.finanzas.shared.application.RequestIdContext;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.security.Principal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.util.context.Context;

/**
 * Resuelve el espacio activo de cada endpoint de negocio. Lee {@code X-Workspace-Id}, comprueba que la persona
 * autenticada sea miembro y deja un {@link WorkspaceAccess} en el exchange y en el contexto de Reactor.
 * Sin cabecera: 400 WORKSPACE_HEADER_REQUIRED. Sin membresía: 403 NOT_A_MEMBER.
 * <p>
 * Corre DESPUÉS de Spring Security (necesita al usuario; el filtro de seguridad tiene orden -100) y antes de los
 * controladores. Como un WebFilter queda fuera del {@code @RestControllerAdvice}, escribe él mismo el problem+json.
 * No se aplica a /workspaces/**, /me/**, /invitations/**, /auth/** ni /backups/restore (el espacio va en la ruta o no hace falta).
 */
@Component
@Order(WorkspaceResolverFilter.ORDER)
class WorkspaceResolverFilter implements WebFilter {

    /** Mayor que el orden del filtro de Spring Security (-100): corre después de él. */
    static final int ORDER = -50;
    static final String HEADER = "X-Workspace-Id";

    private static final String API = "/api/v1/";
    private static final List<String> WITHOUT_ACTIVE_WORKSPACE = List.of(
            "/api/v1/workspaces", "/api/v1/me", "/api/v1/invitations", "/api/v1/auth", "/api/v1/backups/restore");

    private final WorkspaceAccessResolver resolver;

    WorkspaceResolverFilter(WorkspaceAccessResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (HttpMethod.OPTIONS.equals(exchange.getRequest().getMethod())) {
            return chain.filter(exchange);
        }
        String path = RequestPaths.decoded(exchange);
        boolean business = requiresActiveWorkspace(path);
        return currentUser(exchange).map(Optional::of).defaultIfEmpty(Optional.empty()).flatMap(user -> {
            if (user.isEmpty()) {
                return business
                        ? ProblemJsonWriter.write(exchange, HttpStatus.UNAUTHORIZED, "No autenticado",
                                "El token falta, venció o no es válido", "AUTH_TOKEN_INVALID")
                        : chain.filter(exchange);
            }
            UserId userId = user.get();
            exchange.getAttributes().put(RequestIdContext.USER_ID_ATTR, userId.value().toString());
            if (!business) {
                String fromPath = stampWorkspaceFromPath(exchange, path);
                String userText = userId.value().toString();
                return chain.filter(exchange).contextWrite(ctx -> {
                    Context withUser = ctx.put(RequestIdContext.USER_ID_ATTR, userText);
                    return fromPath == null ? withUser : withUser.put(RequestIdContext.WORKSPACE_ID_ATTR, fromPath);
                });
            }
            return resolveWorkspace(exchange, chain, userId);
        });
    }

    static boolean requiresActiveWorkspace(String path) {
        if (!path.startsWith(API)) {
            return false;
        }
        for (String prefix : WITHOUT_ACTIVE_WORKSPACE) {
            if (path.equals(prefix) || path.startsWith(prefix + "/")) {
                return false;
            }
        }
        return true;
    }

    private Mono<Void> resolveWorkspace(ServerWebExchange exchange, WebFilterChain chain, UserId userId) {
        String raw = exchange.getRequest().getHeaders().getFirst(HEADER);
        if (raw == null || raw.isBlank()) {
            return ProblemJsonWriter.write(exchange, HttpStatus.BAD_REQUEST, "Solicitud inválida",
                    "Falta la cabecera " + HEADER, "WORKSPACE_HEADER_REQUIRED");
        }
        WorkspaceId workspaceId;
        try {
            workspaceId = new WorkspaceId(UUID.fromString(raw.strip()));
        } catch (IllegalArgumentException e) {
            return ProblemJsonWriter.write(exchange, HttpStatus.BAD_REQUEST, "Solicitud inválida",
                    "La cabecera " + HEADER + " debe ser un UUID", "WORKSPACE_HEADER_REQUIRED");
        }
        return resolver.resolve(userId, workspaceId).map(Optional::of).defaultIfEmpty(Optional.empty()).flatMap(found -> {
            if (found.isEmpty()) {
                return ProblemJsonWriter.write(exchange, HttpStatus.FORBIDDEN, "Sin permiso",
                        "No perteneces a este espacio", "NOT_A_MEMBER");
            }
            WorkspaceAccess access = found.get();
            exchange.getAttributes().put(WorkspaceAccessContext.ATTR, access);
            exchange.getAttributes().put(RequestIdContext.WORKSPACE_ID_ATTR, workspaceId.value().toString());
            // userId y workspaceId en el contexto de Reactor: los logs y los eventos de dominio (requestId, userId, workspaceId).
            String userText = userId.value().toString();
            String workspaceText = workspaceId.value().toString();
            return chain.filter(exchange).contextWrite(ctx -> ctx.put(WorkspaceAccess.class, access)
                    .put(RequestIdContext.USER_ID_ATTR, userText)
                    .put(RequestIdContext.WORKSPACE_ID_ATTR, workspaceText));
        });
    }

    /** Solo para el log de acceso y los eventos: si la ruta es /workspaces/{uuid}/..., anota ese espacio (no da ningún permiso). */
    private static String stampWorkspaceFromPath(ServerWebExchange exchange, String path) {
        String prefix = "/api/v1/workspaces/";
        if (!path.startsWith(prefix)) {
            return null;
        }
        String rest = path.substring(prefix.length());
        int slash = rest.indexOf('/');
        String segment = slash < 0 ? rest : rest.substring(0, slash);
        try {
            String workspace = UUID.fromString(segment).toString();
            exchange.getAttributes().put(RequestIdContext.WORKSPACE_ID_ATTR, workspace);
            return workspace;
        } catch (IllegalArgumentException ignored) {
            return null;   // no es un UUID: no se anota nada
        }
    }

    /** El usuario autenticado: el nombre del principal es el «sub» del JWT, el id del usuario. */
    private static Mono<UserId> currentUser(ServerWebExchange exchange) {
        return exchange.<Principal>getPrincipal()
                .switchIfEmpty(ReactiveSecurityContextHolder.getContext()
                        .flatMap(context -> Mono.<Principal>justOrEmpty(context.getAuthentication())))
                .flatMap(principal -> {
                    try {
                        return Mono.just(UserId.of(principal.getName()));
                    } catch (IllegalArgumentException e) {
                        return Mono.<UserId>empty();
                    }
                });
    }
}
