package com.finanzas.shared.web;

import com.finanzas.shared.application.RequestIdContext;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/** Una línea de log por petición, al terminar: método, ruta (sin query), estado, duración, usuario y espacio. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
class AccessLogFilter implements WebFilter {

    private static final Logger log = LoggerFactory.getLogger(AccessLogFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        long start = System.nanoTime();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        return chain.filter(exchange)
                .doOnError(failure::set)
                .doFinally(signal -> logAccess(exchange, failure.get(), start));
    }

    private void logAccess(ServerWebExchange exchange, Throwable failure, long startNanos) {
        long ms = (System.nanoTime() - startNanos) / 1_000_000;
        String method = exchange.getRequest().getMethod().name();
        String path = exchange.getRequest().getPath().value();
        int status = statusOf(exchange, failure);
        String user = exchange.getAttribute(RequestIdContext.USER_ID_ATTR);
        String workspace = exchange.getAttribute(RequestIdContext.WORKSPACE_ID_ATTR);
        String requestId = RequestIdContext.from(exchange);
        boolean noise = path.startsWith("/actuator") || path.startsWith("/swagger-ui") || path.startsWith("/webjars");
        try (MDC.MDCCloseable ignored = MDC.putCloseable(RequestIdContext.KEY, requestId == null ? "sin-id" : requestId)) {
            if (noise) {
                log.debug("{} {} -> {} en {} ms", method, path, status, ms);
            } else {
                log.info("{} {} -> {} en {} ms user={} ws={}", method, path, status, ms,
                        user == null ? "-" : user, workspace == null ? "-" : workspace);
            }
        }
    }

    private static int statusOf(ServerWebExchange exchange, Throwable failure) {
        HttpStatusCode code = exchange.getResponse().getStatusCode();
        if (code != null) {
            return code.value();
        }
        if (failure instanceof ResponseStatusException rse) {
            return rse.getStatusCode().value();
        }
        return failure != null ? 500 : 200;
    }
}
