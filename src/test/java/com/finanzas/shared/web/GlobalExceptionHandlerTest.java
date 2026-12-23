package com.finanzas.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.shared.application.RequestIdContext;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import io.r2dbc.spi.R2dbcNonTransientResourceException;
import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;

class GlobalExceptionHandlerTest {

    private static final String ID = "7f3b2c10-1234-4567-8901-abcdef123456";
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    private ServerWebExchange exchange() {
        ServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/x").build());
        exchange.getAttributes().put(RequestIdContext.KEY, ID);
        return exchange;
    }

    @Test
    void regla_de_negocio_es_422_con_code_y_requestId() {
        ProblemDetail p = handler.businessRule(new BusinessRuleException("ACCOUNT_NAME_TAKEN", "Ya existe"), exchange());
        assertThat(p.getStatus()).isEqualTo(422);
        assertThat(p.getProperties()).containsEntry("code", "ACCOUNT_NAME_TAKEN").containsEntry("requestId", ID);
    }

    @Test
    void no_encontrado_es_404() {
        ProblemDetail p = handler.notFound(new NotFoundException("La cuenta"), exchange());
        assertThat(p.getStatus()).isEqualTo(404);
        assertThat(p.getDetail()).isEqualTo("La cuenta no existe");
    }

    @Test
    void sin_permiso_es_403() {
        ProblemDetail p = handler.forbidden(new ForbiddenException("NOT_A_MEMBER", "No perteneces a este espacio"), exchange());
        assertThat(p.getStatus()).isEqualTo(403);
    }

    @Test
    void un_valor_que_la_base_no_admite_es_400_y_no_500() {
        Exception nul = new IllegalStateException(new R2dbcNonTransientResourceException("invalid byte sequence", "22021"));
        assertThat(handler.unexpected(nul, exchange()).getStatus()).isEqualTo(400);
        Exception down = new IllegalStateException(new R2dbcNonTransientResourceException("conexión", "08006"));
        assertThat(handler.unexpected(down, exchange()).getStatus()).isEqualTo(500);
    }

    @Test
    void error_inesperado_es_500_generico_sin_filtrar_el_detalle_interno() {
        ProblemDetail p = handler.unexpected(new IllegalStateException("clave-secreta-interna"), exchange());
        assertThat(p.getStatus()).isEqualTo(500);
        assertThat(p.getDetail()).doesNotContain("clave-secreta-interna").contains(ID);
        assertThat(p.getProperties()).containsEntry("code", "INTERNAL_ERROR").containsEntry("requestId", ID);
    }
}
