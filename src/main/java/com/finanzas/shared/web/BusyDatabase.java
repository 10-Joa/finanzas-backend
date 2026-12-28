package com.finanzas.shared.web;

import io.r2dbc.spi.R2dbcException;
import io.r2dbc.spi.R2dbcTimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebExceptionHandler;
import reactor.core.publisher.Mono;

/**
 * No quedó una conexión libre a tiempo, o una consulta pasó del máximo: 503, para que se reintente. Los controladores lo
 * responden en {@link GlobalExceptionHandler}; aquí llega lo que falla antes, como comprobar la sesión.
 */
@Component
@Order(-2)
class BusyDatabase implements WebExceptionHandler {

    static final String TITLE = "Servicio ocupado";
    static final String DETAIL = "Hay demasiada gente usando la app ahora mismo. Vuelve a intentarlo en unos segundos";
    static final String CODE = "SERVICE_BUSY";
    static final String RETRY_AFTER = "5";
    /** PostgreSQL: consulta cancelada por {@code statement_timeout}, y sin sitio para más conexiones. */
    private static final String CANCELED = "57014";
    private static final String TOO_MANY_CONNECTIONS = "53300";

    private static final Logger log = LoggerFactory.getLogger(BusyDatabase.class);

    static boolean isCause(Throwable error) {
        for (Throwable e = error; e != null; e = e.getCause()) {
            if (e instanceof R2dbcTimeoutException || e instanceof R2dbcException r2dbc
                    && (CANCELED.equals(r2dbc.getSqlState()) || TOO_MANY_CONNECTIONS.equals(r2dbc.getSqlState()))) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable error) {
        if (exchange.getResponse().isCommitted() || !isCause(error)) {
            return Mono.error(error);
        }
        log.error("La base de datos no responde a tiempo: {}", error.toString());
        exchange.getResponse().getHeaders().set("Retry-After", RETRY_AFTER);
        return ProblemJsonWriter.write(exchange, HttpStatus.SERVICE_UNAVAILABLE, TITLE, DETAIL, CODE);
    }
}
