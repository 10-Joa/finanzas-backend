package com.finanzas.shared.web;

import com.finanzas.shared.application.ClientDevice;
import com.finanzas.shared.application.RequestIdContext;
import com.finanzas.shared.application.RequestLanguage;
import java.util.UUID;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Da a cada petición un identificador (X-Request-Id). Si el cliente envía un UUID válido se respeta;
 * si falta o no es válido se genera uno (así nadie puede inyectar texto en los logs).
 * El id vuelve siempre en la cabecera de la respuesta y viaja en el contexto de Reactor hacia los logs.
 * Corre primero de todos los filtros, incluso antes de la seguridad, para que hasta un 401 lleve el id.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestIdFilter implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String incoming = exchange.getRequest().getHeaders().getFirst(RequestIdContext.HEADER);
        String requestId = isUuid(incoming) ? incoming : UUID.randomUUID().toString();
        exchange.getAttributes().put(RequestIdContext.KEY, requestId);
        exchange.getResponse().getHeaders().set(RequestIdContext.HEADER, requestId);
        return chain.filter(exchange).contextWrite(ctx -> ClientDevice.write(
                RequestLanguage.write(ctx.put(RequestIdContext.KEY, requestId), exchange.getRequest().getHeaders().getFirst(HttpHeaders.ACCEPT_LANGUAGE)),
                exchange.getRequest().getHeaders().getFirst(HttpHeaders.USER_AGENT)));
    }

    private static boolean isUuid(String value) {
        if (value == null || value.length() != 36) {
            return false;
        }
        try {
            UUID.fromString(value);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
