package com.finanzas.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.net.URI;
import org.springframework.http.HttpMethod;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import com.finanzas.identity.support.TestClock;
import com.finanzas.shared.application.UsageStore;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import reactor.core.publisher.Mono;

class RateLimitFilterTest {

    private final TestClock clock = new TestClock();
    private final RateLimitFilter filter = new RateLimitFilter(clock, 2, Duration.ofMinutes(10), 1, 0, UsageStore.NONE);

    private int status(URI uri, String ip) {
        return status(MockServerHttpRequest.method(HttpMethod.POST, uri), ip);
    }

    private int status(HttpMethod method, String path, String ip) {
        return status(MockServerHttpRequest.method(method, path), ip);
    }

    private int status(MockServerHttpRequest.BaseBuilder<?> request, String ip) {
        MockServerWebExchange exchange = MockServerWebExchange.from(request.remoteAddress(new InetSocketAddress(ip, 1234)));
        filter.filter(exchange, e -> {
            e.getResponse().setStatusCode(HttpStatus.OK);
            return Mono.empty();
        }).block();
        return exchange.getResponse().getStatusCode().value();
    }

    private int login(String ip) {
        return status(HttpMethod.POST, "/api/v1/auth/login", ip);
    }

    @Test
    void cuenta_por_direccion_y_ruta_y_se_libera_con_el_tiempo() {
        assertThat(List.of(login("10.0.0.1"), login("10.0.0.1"), login("10.0.0.1"))).containsExactly(200, 200, 429);
        assertThat(login("10.0.0.2")).isEqualTo(200);
        assertThat(status(HttpMethod.POST, "/api/v1/auth/register", "10.0.0.1")).isEqualTo(200);
        clock.advance(Duration.ofMinutes(10));
        assertThat(login("10.0.0.1")).isEqualTo(200);
    }

    @Test
    void crear_cuentas_tiene_su_propio_limite_por_hora() {
        assertThat(status(HttpMethod.POST, "/api/v1/auth/register", "10.0.0.1")).isEqualTo(200);
        clock.advance(Duration.ofMinutes(59));
        assertThat(status(HttpMethod.POST, "/api/v1/auth/register", "10.0.0.1")).isEqualTo(429);
        assertThat(status(HttpMethod.POST, "/api/v1/auth/register", "10.0.0.2")).isEqualTo(200);
        clock.advance(Duration.ofMinutes(1));
        assertThat(status(HttpMethod.POST, "/api/v1/auth/register", "10.0.0.1")).isEqualTo(200);
    }

    @Test
    void escribir_la_ruta_de_otra_forma_no_evita_el_limite() {
        URI encoded = URI.create("/api/v1/auth/%6Cogin");
        URI matrix = URI.create("/api/v1/auth/login;x=1");
        assertThat(List.of(login("10.0.0.1"), status(encoded, "10.0.0.1"), status(matrix, "10.0.0.1"), status(encoded, "10.0.0.1")))
                .containsExactly(200, 200, 429, 429);
    }

    @Test
    void las_demas_rutas_no_tienen_limite() {
        for (int i = 0; i < 5; i++) {
            assertThat(status(HttpMethod.POST, "/api/v1/auth/refresh", "10.0.0.1")).isEqualTo(200);
            assertThat(status(HttpMethod.POST, "/api/v1/transactions", "10.0.0.1")).isEqualTo(200);
            assertThat(status(HttpMethod.OPTIONS, "/api/v1/auth/login", "10.0.0.1")).isEqualTo(200);
        }
    }

    @Test
    void en_ipv6_cuenta_la_red_entera() {
        login("2001:db8:1:2::1");
        login("2001:db8:1:2::2");
        assertThat(login("2001:db8:1:2:ffff::9")).isEqualTo(429);
        assertThat(login("2001:db8:1:3::1")).isEqualTo(200);
    }

    @Test
    void detras_de_un_proxy_cuenta_la_direccion_que_puso_el_proxy_y_no_la_que_escribe_el_cliente() {
        RateLimitFilter behind = new RateLimitFilter(clock, 2, Duration.ofMinutes(10), 1, 1, UsageStore.NONE);
        assertThat(List.of(through(behind, "9.9.9.1, 1.1.1.1"), through(behind, "9.9.9.2, 1.1.1.1"), through(behind, "9.9.9.3, 1.1.1.1")))
                .containsExactly(200, 200, 429);
        assertThat(through(behind, "9.9.9.3, 2.2.2.2")).isEqualTo(200);
        assertThat(through(behind, "no-es-una-ip")).isEqualTo(200);
        // Sin proxy delante, la cabecera no cuenta
        assertThat(List.of(through(filter, "1.1.1.1"), through(filter, "1.1.1.2"), through(filter, "1.1.1.3"))).containsExactly(200, 200, 429);
    }

    private static int through(RateLimitFilter limit, String forwardedFor) {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/auth/login")
                .header("X-Forwarded-For", forwardedFor).header("Forwarded", "for=" + forwardedFor.hashCode())
                .remoteAddress(new InetSocketAddress("10.0.0.9", 1234)));
        limit.filter(exchange, e -> {
            e.getResponse().setStatusCode(HttpStatus.OK);
            return Mono.empty();
        }).block();
        return exchange.getResponse().getStatusCode().value();
    }
}
