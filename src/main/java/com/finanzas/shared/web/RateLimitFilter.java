package com.finanzas.shared.web;

import com.finanzas.shared.application.RequestLimiter;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Límite de peticiones por dirección IP en las rutas que se pueden usar para adivinar contraseñas o enlaces, crear cuentas
 * en masa o llenar un correo de mensajes. Cada ruta cuenta por separado. Al pasarse responde 429 con {@code Retry-After}.
 * Corre después de la seguridad, para que la respuesta lleve las cabeceras de CORS y el navegador pueda leerla.
 */
@Component
@Order(RateLimitFilter.ORDER)
class RateLimitFilter implements WebFilter {

    static final int ORDER = WorkspaceResolverFilter.ORDER - 10;
    private static final String REGISTER = "/api/v1/auth/register";
    private static final Set<String> LIMITED = Set.of(REGISTER, "/api/v1/auth/login", "/api/v1/auth/forgot-password",
            "/api/v1/auth/reset-password", "/api/v1/invitations/preview", "/api/v1/invitations/accept", "/api/v1/invitations/decline");
    private static final int IPV6_NETWORK_BYTES = 8;

    private final RequestLimiter limiter;
    /** Aparte y menor: cada registro envía un correo a la dirección que se escriba. */
    private final RequestLimiter registrations;

    RateLimitFilter(Clock clock, @Value("${app.rate-limit.max-requests}") int maxRequests, @Value("${app.rate-limit.window}") Duration window,
                    @Value("${app.rate-limit.max-registrations}") int maxRegistrations) {
        this.limiter = new RequestLimiter(clock, maxRequests, window);
        this.registrations = new RequestLimiter(clock, maxRegistrations, Duration.ofHours(1));
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = RequestPaths.decoded(exchange);
        if (!HttpMethod.POST.equals(exchange.getRequest().getMethod()) || !LIMITED.contains(path)) {
            return chain.filter(exchange);
        }
        return (path.equals(REGISTER) ? registrations : limiter).use(path + "|" + client(exchange.getRequest().getRemoteAddress())).map(wait -> {
            exchange.getResponse().getHeaders().set("Retry-After", String.valueOf(Math.max(1, wait.toSeconds())));
            return ProblemJsonWriter.write(exchange, HttpStatus.TOO_MANY_REQUESTS, "Demasiados intentos",
                    "Demasiadas peticiones seguidas. Espera un momento antes de volver a intentar", "AUTH_TOO_MANY_ATTEMPTS");
        }).orElseGet(() -> chain.filter(exchange));
    }

    /** En IPv6 cuenta la red (/64): una sola conexión dispone de millones de direcciones. */
    private static String client(InetSocketAddress remote) {
        if (remote == null || remote.getAddress() == null) {
            return "desconocida";
        }
        InetAddress address = remote.getAddress();
        return address instanceof Inet6Address ? HexFormat.of().formatHex(address.getAddress(), 0, IPV6_NETWORK_BYTES)
                : address.getHostAddress();
    }
}
