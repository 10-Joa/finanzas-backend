package com.finanzas.shared.web;

import com.finanzas.shared.application.RequestIdContext;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Escribe un error application/problem+json directamente en la respuesta.
 * Lo usan los manejadores de seguridad (401 y 403), que actúan antes de llegar a un controlador.
 */
public final class ProblemJsonWriter {

    private ProblemJsonWriter() {
    }

    public static Mono<Void> write(ServerWebExchange exchange, HttpStatus status, String title, String detail, String code) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        String requestId = RequestIdContext.from(exchange);
        String json = "{\"type\":\"about:blank\",\"title\":\"" + escape(Translations.to(exchange, title)) + "\",\"status\":" + status.value()
                + ",\"detail\":\"" + escape(Translations.to(exchange, detail)) + "\",\"code\":\"" + escape(code) + "\""
                + (requestId != null ? ",\"requestId\":\"" + escape(requestId) + "\"" : "") + "}";
        DataBuffer buffer = response.bufferFactory().wrap(json.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
