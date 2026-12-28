package com.finanzas.shared.web;

import java.util.stream.Collectors;
import org.springframework.http.server.PathContainer.PathSegment;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.server.ServerWebExchange;

/** La ruta tal como la compara el enrutador: {@code /auth/%6Cogin} y {@code /auth/login;x=1} son {@code /auth/login}. */
final class RequestPaths {

    private RequestPaths() {
    }

    static String decoded(ServerWebExchange exchange) {
        return decoded(exchange.getRequest());
    }

    static String decoded(ServerHttpRequest request) {
        return request.getPath().pathWithinApplication().elements().stream()
                .map(element -> element instanceof PathSegment segment ? segment.valueToMatch() : element.value())
                .collect(Collectors.joining());
    }
}
