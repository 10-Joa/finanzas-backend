package com.finanzas.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceAccessResolver;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.shared.application.RequestIdContext;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.security.Principal;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class WorkspaceResolverFilterTest {

    private static final UUID USER = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID MINE = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID OTHERS = UUID.fromString("33333333-3333-4333-8333-333333333333");

    /** Solo es miembro (EDITOR) del espacio MINE. */
    private final WorkspaceAccessResolver resolver = (user, workspace) -> workspace.value().equals(MINE)
            ? Mono.just(new WorkspaceAccess(workspace, user, WorkspaceRole.EDITOR))
            : Mono.empty();
    private final WorkspaceResolverFilter filter = new WorkspaceResolverFilter(resolver);

    private final AtomicBoolean chainCalled = new AtomicBoolean();
    private final AtomicReference<Object> accessInContext = new AtomicReference<>();
    private final AtomicReference<Object> userInContext = new AtomicReference<>();
    private final AtomicReference<Object> workspaceInContext = new AtomicReference<>();

    private ServerWebExchange run(MockServerHttpRequest.BaseBuilder<?> request, boolean authenticated) {
        ServerWebExchange exchange = MockServerWebExchange.from(request.build());
        if (authenticated) {
            Principal principal = USER::toString;
            exchange = exchange.mutate().principal(Mono.just(principal)).build();
        }
        WebFilterChain chain = e -> Mono.deferContextual(ctx -> {
            chainCalled.set(true);
            accessInContext.set(ctx.getOrDefault(WorkspaceAccess.class, null));
            userInContext.set(ctx.getOrDefault(RequestIdContext.USER_ID_ATTR, null));
            workspaceInContext.set(ctx.getOrDefault(RequestIdContext.WORKSPACE_ID_ATTR, null));
            return Mono.empty();
        });
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();
        return exchange;
    }

    private static MockServerHttpRequest.BaseBuilder<?> get(String path, UUID workspace) {
        MockServerHttpRequest.BaseBuilder<?> request = MockServerHttpRequest.get(path);
        return workspace == null ? request : request.header(WorkspaceResolverFilter.HEADER, workspace.toString());
    }

    private static String body(ServerWebExchange exchange) {
        return ((org.springframework.mock.http.server.reactive.MockServerHttpResponse) exchange.getResponse())
                .getBodyAsString().block();
    }

    @Test
    void corre_despues_de_spring_security_cuyo_filtro_tiene_orden_menos_100() {
        int order = WorkspaceResolverFilter.class.getAnnotation(Order.class).value();
        assertThat(order).isEqualTo(WorkspaceResolverFilter.ORDER);
        assertThat(order).isGreaterThan(-100);
    }

    @Test
    void decide_que_rutas_necesitan_espacio_activo() {
        assertThat(WorkspaceResolverFilter.requiresActiveWorkspace("/api/v1/accounts")).isTrue();
        assertThat(WorkspaceResolverFilter.requiresActiveWorkspace("/api/v1/transactions/abc")).isTrue();
        for (String path : new String[] {"/api/v1/workspaces", "/api/v1/workspaces/" + MINE + "/members", "/api/v1/me",
                "/api/v1/me/invitations", "/api/v1/invitations/accept", "/api/v1/auth/login", "/actuator/health",
                "/openapi.yaml"}) {
            assertThat(WorkspaceResolverFilter.requiresActiveWorkspace(path)).as(path).isFalse();
        }
        assertThat(WorkspaceResolverFilter.requiresActiveWorkspace("/api/v1/workspacesX")).isTrue();
    }

    @Test
    void sin_cabecera_responde_400_workspace_header_required() {
        ServerWebExchange exchange = run(get("/api/v1/accounts", null), true);
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(body(exchange)).contains("\"code\":\"WORKSPACE_HEADER_REQUIRED\"");
        assertThat(chainCalled).isFalse();
    }

    @Test
    void con_una_cabecera_que_no_es_uuid_responde_400() {
        ServerWebExchange exchange = run(MockServerHttpRequest.get("/api/v1/accounts").header("X-Workspace-Id", "hola"), true);
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(body(exchange)).contains("WORKSPACE_HEADER_REQUIRED");
        assertThat(chainCalled).isFalse();
    }

    @Test
    void en_un_espacio_ajeno_responde_403_not_a_member_sin_llegar_al_controlador() {
        ServerWebExchange exchange = run(get("/api/v1/accounts", OTHERS), true);
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(body(exchange)).contains("\"code\":\"NOT_A_MEMBER\"");
        assertThat(chainCalled).isFalse();
    }

    @Test
    void con_membresia_deja_el_acceso_en_el_exchange_y_en_el_contexto_de_reactor() {
        ServerWebExchange exchange = run(get("/api/v1/accounts", MINE), true);

        assertThat(chainCalled).isTrue();
        WorkspaceAccess access = WorkspaceAccessContext.from(exchange);
        assertThat(access.workspaceId().value()).isEqualTo(MINE);
        assertThat(access.userId()).isEqualTo(new UserId(USER));
        assertThat(access.role()).isEqualTo(WorkspaceRole.EDITOR);
        assertThat(accessInContext.get()).isEqualTo(access);
        // y el contexto lleva userId y workspaceId: los usan los logs (MDC) y los eventos de dominio
        assertThat(userInContext.get()).isEqualTo(USER.toString());
        assertThat(workspaceInContext.get()).isEqualTo(MINE.toString());
        assertThat((String) exchange.getAttribute(RequestIdContext.WORKSPACE_ID_ATTR)).isEqualTo(MINE.toString());
        assertThat((String) exchange.getAttribute(RequestIdContext.USER_ID_ATTR)).isEqualTo(USER.toString());
    }

    @Test
    void las_rutas_con_el_espacio_en_la_ruta_no_exigen_la_cabecera() {
        ServerWebExchange exchange = run(get("/api/v1/workspaces/" + MINE + "/members", null), true);
        assertThat(chainCalled).isTrue();
        assertThat(WorkspaceAccessContext.from(exchange)).isNull();
        assertThat((String) exchange.getAttribute(RequestIdContext.WORKSPACE_ID_ATTR)).isEqualTo(MINE.toString());
        assertThat((String) exchange.getAttribute(RequestIdContext.USER_ID_ATTR)).isEqualTo(USER.toString());
        assertThat(userInContext.get()).isEqualTo(USER.toString());
        assertThat(workspaceInContext.get()).isEqualTo(MINE.toString());
    }

    @Test
    void sin_sesion_una_ruta_de_negocio_responde_401_y_una_publica_sigue_su_camino() {
        ServerWebExchange business = run(get("/api/v1/accounts", MINE), false);
        assertThat(business.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(chainCalled).isFalse();

        run(MockServerHttpRequest.post("/api/v1/invitations/preview"), false);
        assertThat(chainCalled).isTrue();
    }

    @Test
    void las_peticiones_options_de_cors_pasan_sin_comprobar_nada() {
        run(MockServerHttpRequest.options("/api/v1/accounts"), false);
        assertThat(chainCalled).isTrue();
    }

    @Test
    void el_argumento_current_workspace_exige_que_el_filtro_haya_corrido() {
        ServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/accounts").build());
        assertThat(WorkspaceAccessContext.from(exchange)).isNull();
    }
}
