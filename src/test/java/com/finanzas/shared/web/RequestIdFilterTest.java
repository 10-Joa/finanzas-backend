package com.finanzas.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.shared.application.RequestIdContext;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class RequestIdFilterTest {

    private static final String VALID = "7f3b2c10-1234-4567-8901-abcdef123456";
    private final RequestIdFilter filter = new RequestIdFilter();

    private ServerWebExchange run(MockServerHttpRequest.BaseBuilder<?> request, AtomicReference<Object> seenInContext) {
        ServerWebExchange exchange = MockServerWebExchange.from(request.build());
        WebFilterChain chain = e -> Mono.deferContextual(ctx -> {
            seenInContext.set(ctx.getOrDefault(RequestIdContext.KEY, null));
            return Mono.empty();
        });
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();
        return exchange;
    }

    @Test
    void genera_un_uuid_cuando_no_llega() {
        AtomicReference<Object> seen = new AtomicReference<>();
        ServerWebExchange exchange = run(MockServerHttpRequest.get("/x"), seen);
        String id = exchange.getResponse().getHeaders().getFirst(RequestIdContext.HEADER);
        assertThat(UUID.fromString(id)).isNotNull();
        assertThat(RequestIdContext.from(exchange)).isEqualTo(id);
        assertThat(seen.get()).isEqualTo(id);
    }

    @Test
    void respeta_un_uuid_valido_del_cliente() {
        AtomicReference<Object> seen = new AtomicReference<>();
        ServerWebExchange exchange = run(MockServerHttpRequest.get("/x").header(RequestIdContext.HEADER, VALID), seen);
        assertThat(exchange.getResponse().getHeaders().getFirst(RequestIdContext.HEADER)).isEqualTo(VALID);
        assertThat(seen.get()).isEqualTo(VALID);
    }

    @Test
    void reemplaza_un_valor_que_no_es_uuid() {
        AtomicReference<Object> seen = new AtomicReference<>();
        ServerWebExchange exchange = run(MockServerHttpRequest.get("/x").header(RequestIdContext.HEADER, "no-soy-un-uuid"), seen);
        String id = exchange.getResponse().getHeaders().getFirst(RequestIdContext.HEADER);
        assertThat(id).isNotEqualTo("no-soy-un-uuid");
        assertThat(UUID.fromString(id)).isNotNull();
    }

    @Test
    void la_cabecera_sale_incluso_si_la_cadena_falla() {
        ServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/x").build());
        WebFilterChain failing = e -> Mono.error(new IllegalStateException("falla"));
        StepVerifier.create(filter.filter(exchange, failing)).expectError(IllegalStateException.class).verify();
        assertThat(exchange.getResponse().getHeaders().getFirst(RequestIdContext.HEADER)).isNotBlank();
    }
}
