package com.finanzas.shared.web;

import com.finanzas.shared.application.RequestIdContext;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.TooManyRequestsException;
import com.finanzas.shared.domain.UnauthorizedException;
import com.finanzas.shared.domain.ValidationException;
import io.r2dbc.spi.R2dbcException;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.ServerWebInputException;

/**
 * Traduce los errores a application/problem+json (RFC 7807), con "code" y "requestId".
 * Los errores inesperados responden 500 genérico (sin trazas) y se registran completos con el requestId. De los demás solo se
 * registra el código: el mensaje puede llevar el nombre o el correo de alguien.
 */
@RestControllerAdvice
class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail notFound(NotFoundException e, ServerWebExchange exchange) {
        logWith(exchange, () -> log.debug("No encontrado [{}]", e.code()));
        return problem(HttpStatus.NOT_FOUND, "No encontrado", e.getMessage(), e.code(), exchange);
    }

    @ExceptionHandler(BusinessRuleException.class)
    ProblemDetail businessRule(BusinessRuleException e, ServerWebExchange exchange) {
        logWith(exchange, () -> log.info("Regla de negocio incumplida [{}]", e.code()));
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "Regla de negocio incumplida", e.getMessage(), e.code(), exchange);
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail conflict(ConflictException e, ServerWebExchange exchange) {
        logWith(exchange, () -> log.info("Conflicto [{}]", e.code()));
        return problem(HttpStatus.CONFLICT, "Conflicto", e.getMessage(), e.code(), exchange);
    }

    @ExceptionHandler(ForbiddenException.class)
    ProblemDetail forbidden(ForbiddenException e, ServerWebExchange exchange) {
        logWith(exchange, () -> log.warn("Acceso denegado [{}]", e.code()));
        return problem(HttpStatus.FORBIDDEN, "Sin permiso", e.getMessage(), e.code(), exchange);
    }

    @ExceptionHandler(UnauthorizedException.class)
    ProblemDetail unauthorized(UnauthorizedException e, ServerWebExchange exchange) {
        logWith(exchange, () -> log.warn("No autenticado [{}]", e.code()));
        return problem(HttpStatus.UNAUTHORIZED, "No autenticado", e.getMessage(), e.code(), exchange);
    }

    @ExceptionHandler(ValidationException.class)
    ProblemDetail domainValidation(ValidationException e, ServerWebExchange exchange) {
        logWith(exchange, () -> log.info("Validación fallida en {}", e.field()));
        ProblemDetail p = problem(HttpStatus.BAD_REQUEST, "Solicitud inválida", e.getMessage(), e.code(), exchange);
        p.setProperty("errors", List.of(Map.of("field", e.field(), "message", Translations.to(exchange, e.getMessage()))));
        return p;
    }

    @ExceptionHandler(TooManyRequestsException.class)
    ProblemDetail tooManyRequests(TooManyRequestsException e, ServerWebExchange exchange) {
        logWith(exchange, () -> log.warn("Demasiados intentos [{}]", e.code()));
        exchange.getResponse().getHeaders().set("Retry-After", String.valueOf(e.retryAfterSeconds()));
        return problem(HttpStatus.TOO_MANY_REQUESTS, "Demasiados intentos", e.getMessage(), e.code(), exchange);
    }

    @ExceptionHandler(WebExchangeBindException.class)
    ProblemDetail validation(WebExchangeBindException e, ServerWebExchange exchange) {
        ProblemDetail p = problem(HttpStatus.BAD_REQUEST, "Solicitud inválida", "Hay campos inválidos", "VALIDATION_ERROR", exchange);
        List<Map<String, String>> errors = e.getFieldErrors().stream()
                .map(f -> Map.of("field", f.getField(), "message", Translations.to(exchange, String.valueOf(f.getDefaultMessage()))))
                .toList();
        p.setProperty("errors", errors);
        logWith(exchange, () -> log.info("Validación fallida: {} campo(s)", errors.size()));
        return p;
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ProblemDetail parameterValidation(HandlerMethodValidationException e, ServerWebExchange exchange) {
        logWith(exchange, () -> log.info("Parámetros inválidos"));
        return problem(HttpStatus.BAD_REQUEST, "Solicitud inválida", "Hay parámetros inválidos", "VALIDATION_ERROR", exchange);
    }

    @ExceptionHandler(ServerWebInputException.class)
    ProblemDetail malformedInput(ServerWebInputException e, ServerWebExchange exchange) {
        logWith(exchange, () -> log.info("Entrada mal formada: {}", e.getReason()));
        return problem(HttpStatus.BAD_REQUEST, "Solicitud inválida", "El cuerpo o los parámetros están mal formados", "BAD_REQUEST", exchange);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ProblemDetail responseStatus(ResponseStatusException e, ServerWebExchange exchange) {
        HttpStatus status = HttpStatus.resolve(e.getStatusCode().value());
        logWith(exchange, () -> log.info("Respuesta {}: {}", e.getStatusCode().value(), e.getReason()));
        ProblemDetail p = ProblemDetail.forStatusAndDetail(e.getStatusCode(), Translations.to(exchange, e.getReason() == null ? title(status) : e.getReason()));
        p.setTitle(Translations.to(exchange, title(status)));
        p.setProperty("code", "HTTP_" + e.getStatusCode().value());
        addRequestId(p, exchange);
        return p;
    }

    /** Los que pone el propio servidor web, que solo traen su nombre en inglés. */
    private static String title(HttpStatus status) {
        return switch (status) {
            case NOT_FOUND -> "Esa ruta no existe";
            case METHOD_NOT_ALLOWED -> "Esa ruta no admite este método";
            case UNSUPPORTED_MEDIA_TYPE, NOT_ACCEPTABLE -> "Formato no admitido";
            case REQUEST_TIMEOUT -> "La petición tardó demasiado";
            case CONTENT_TOO_LARGE -> "La petición es demasiado grande";
            case null, default -> "No se pudo atender la petición";
        };
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(Exception e, ServerWebExchange exchange) {
        if (BusyDatabase.isCause(e)) {
            logWith(exchange, () -> log.error("La base de datos no responde a tiempo: {}", e.toString()));
            exchange.getResponse().getHeaders().set("Retry-After", BusyDatabase.RETRY_AFTER);
            return problem(HttpStatus.SERVICE_UNAVAILABLE, BusyDatabase.TITLE, BusyDatabase.DETAIL, BusyDatabase.CODE, exchange);
        }
        if (isInvalidData(e)) {
            logWith(exchange, () -> log.warn("La base de datos rechazó un valor", e));
            return problem(HttpStatus.BAD_REQUEST, "Solicitud inválida", "Algún dato tiene un valor que no se puede guardar", "BAD_REQUEST", exchange);
        }
        logWith(exchange, () -> log.error("Error inesperado", e));
        String requestId = RequestIdContext.from(exchange);
        String detail = "Ocurrió un error inesperado. Indica este código de soporte: " + (requestId == null ? "sin-id" : requestId);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno", detail, "INTERNAL_ERROR", exchange);
    }

    /** PostgreSQL, clase 22: número fuera de rango, fecha imposible o un carácter nulo dentro de un texto. */
    private static boolean isInvalidData(Throwable error) {
        for (Throwable e = error; e != null; e = e.getCause()) {
            if (e instanceof R2dbcException r2dbc && r2dbc.getSqlState() != null && r2dbc.getSqlState().startsWith("22")) {
                return true;
            }
        }
        return false;
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail, String code, ServerWebExchange exchange) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, Translations.to(exchange, detail));
        p.setTitle(Translations.to(exchange, title));
        p.setProperty("code", code);
        addRequestId(p, exchange);
        return p;
    }

    private static void addRequestId(ProblemDetail p, ServerWebExchange exchange) {
        String requestId = RequestIdContext.from(exchange);
        if (requestId != null) {
            p.setProperty("requestId", requestId);
        }
    }

    /** Escribe el log con el requestId en el MDC, sin depender del hilo en el que corra el handler. */
    private static void logWith(ServerWebExchange exchange, Runnable action) {
        String requestId = RequestIdContext.from(exchange);
        if (requestId == null) {
            action.run();
            return;
        }
        try (MDC.MDCCloseable ignored = MDC.putCloseable(RequestIdContext.KEY, requestId)) {
            action.run();
        }
    }
}
