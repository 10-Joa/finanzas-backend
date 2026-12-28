package com.finanzas.identity.adapter.out.mail;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.application.port.out.SendEmailPort.EmailMessage;
import com.finanzas.identity.application.port.out.SendEmailPort.EmailNotSentException;
import com.finanzas.identity.support.Expect;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

class BrevoEmailAdapterTest {

    private static final EmailMessage MESSAGE = new EmailMessage("ana@correo.com", "Asunto con ñ", "en texto", "<p>en html</p>");

    private final Deque<Integer> answers = new ArrayDeque<>();
    private final List<String> bodies = new ArrayList<>();
    private final List<String> requests = new ArrayList<>();
    private final DisposableServer server = HttpServer.create().port(0).handle((request, response) -> request.receive().aggregate().asString()
            .flatMap(body -> {
                bodies.add(body);
                requests.add(request.method() + " " + request.fullPath() + " " + request.requestHeaders().get("api-key"));
                return response.status(answers.isEmpty() ? 201 : answers.poll()).sendString(Mono.just("{\"message\":\"ana@correo.com\"}")).then();
            })).bindNow();
    private final BrevoEmailAdapter adapter = new BrevoEmailAdapter("http://localhost:" + server.port(), "clave", "Finanzas <app@example.com>",
            Duration.ofMillis(1));

    @AfterEach
    void stop() {
        server.disposeNow();
    }

    @Test
    void envia_el_correo_con_la_clave_y_el_remitente() {
        assertThat(adapter.send(MESSAGE).block()).isTrue();
        assertThat(requests).containsExactly("POST /v3/smtp/email clave");
        assertThat(bodies.getFirst()).contains("\"email\":\"app@example.com\"", "\"name\":\"Finanzas\"", "\"email\":\"ana@correo.com\"",
                "Asunto con ñ", "en texto", "<p>en html</p>");
    }

    @Test
    void lo_pasajero_se_reintenta_con_la_misma_clave_y_lo_definitivo_no() {
        answers.addAll(List.of(503, 429));
        assertThat(adapter.send(MESSAGE).block()).isTrue();
        assertThat(bodies).hasSize(3);
        assertThat(bodies.stream().map(b -> b.replaceAll(".*idempotencyKey\":\"([^\"]+).*", "$1")).distinct()).hasSize(1);

        answers.add(400);
        EmailNotSentException e = Expect.thrown(EmailNotSentException.class, () -> adapter.send(MESSAGE).block());
        assertThat(e.getMessage()).isEqualTo("HTTP 400");
        assertThat(bodies).hasSize(4);
    }
}
