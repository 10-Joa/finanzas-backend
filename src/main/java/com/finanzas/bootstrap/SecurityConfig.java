package com.finanzas.bootstrap;

import com.finanzas.identity.api.LeavingAccount;
import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.shared.web.ProblemJsonWriter;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.security.web.server.header.ReferrerPolicyServerHttpHeadersWriter.ReferrerPolicy;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import reactor.core.publisher.Mono;

/**
 * Seguridad GLOBAL: todo exige un JWT válido salvo las rutas públicas listadas aquí.
 * Si olvidas proteger una ruta nueva, queda protegida. La firma y validación del JWT (RS256) están en identity.adapter.out.security.JwtConfig.
 */
@Configuration
@EnableWebFluxSecurity
@EnableConfigurationProperties(IdentityProperties.class)
class SecurityConfig {

    private static final String[] PUBLIC_POST = {
        "/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/refresh",
        "/api/v1/auth/forgot-password", "/api/v1/auth/reset-password",
        "/api/v1/invitations/preview", "/api/v1/invitations/decline"
    };
    private static final String[] PUBLIC_GET = {
        // Sin /actuator/health: consulta la base, y visitarla la mantendría despierta gastando sus horas
        "/actuator/health/liveness", "/actuator/health/readiness",
        "/swagger-ui.html", "/swagger-ui/**", "/openapi.yaml", "/v3/api-docs/**", "/webjars/**"
    };

    private static final Duration HSTS_MAX_AGE = Duration.ofDays(365);

    /**
     * Solo la web propia ({@code FRONTEND_URL}) puede llamar al API desde un navegador. Sin cookies: la sesión viaja en
     * {@code Authorization}, así que no hacen falta credenciales. Las cabeceras expuestas son las que el frontend lee.
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource(IdentityProperties properties) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of(properties.frontendUrl().replaceAll("/+$", "")));
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Workspace-Id", "X-Request-Id", "Idempotency-Key", "If-None-Match"));
        cors.setExposedHeaders(List.of("X-Request-Id", "Content-Disposition", "ETag", "Retry-After"));
        cors.setMaxAge(Duration.ofHours(1));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        source.registerCorsConfiguration("/actuator/health/liveness", cors); // la web espera aquí a que el servidor despierte
        return source;
    }

    @Bean
    SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http, IdentityProperties properties, @Value("${management.server.port:}") String managementPort) {
        // Las métricas solo se abren si van por un puerto interno (producción); en el puerto del API esa ruta no existe.
        List<String> publicGet = new ArrayList<>(List.of(PUBLIC_GET));
        if (!managementPort.isBlank()) {
            publicGet.add("/actuator/prometheus");
        }
        ServerAuthenticationEntryPoint unauthorized = (exchange, e) -> ProblemJsonWriter.write(exchange,
                HttpStatus.UNAUTHORIZED, "No autenticado", "El token falta, venció o no es válido", "AUTH_TOKEN_INVALID");
        ServerAccessDeniedHandler forbidden = (exchange, e) -> exchange.getPrincipal()
                .map(who -> who instanceof Authentication authentication && LeavingAccount.is(authentication))
                .defaultIfEmpty(false)
                .flatMap(leaving -> leaving
                        ? ProblemJsonWriter.write(exchange, HttpStatus.FORBIDDEN, "Cuenta por eliminarse",
                                "Pediste eliminar tu cuenta. Recupérala para seguir usándola", "ACCOUNT_LEAVING")
                        : ProblemJsonWriter.write(exchange, HttpStatus.FORBIDDEN, "Sin permiso", "No tienes permiso para esta acción",
                                "ROLE_INSUFFICIENT"));
        return http
                .cors(Customizer.withDefaults())
                // Spring ya envía nosniff, X-Frame-Options: DENY y no-store. HSTS sale si la web es HTTPS: detrás de un proxy
                // la petición llega siempre por HTTP.
                .headers(h -> h.referrerPolicy(r -> r.policy(ReferrerPolicy.NO_REFERRER))
                        .hsts(ServerHttpSecurity.HeaderSpec.HstsSpec::disable)
                        .writer(exchange -> Mono.fromRunnable(() -> {
                            if (properties.frontendUrl().startsWith("https://")) {
                                exchange.getResponse().getHeaders().set("Strict-Transport-Security", "max-age=" + HSTS_MAX_AGE.toSeconds());
                            }
                        })))
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .requestCache(ServerHttpSecurity.RequestCacheSpec::disable)
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .exceptionHandling(e -> e.authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
                .authorizeExchange(ex -> ex
                        .pathMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .pathMatchers(HttpMethod.POST, PUBLIC_POST).permitAll()
                        .pathMatchers(HttpMethod.GET, publicGet.toArray(String[]::new)).permitAll()
                        .matchers(LeavingAccount.ALLOWED).authenticated()
                        .anyExchange().access((authentication, context) -> authentication
                                .map(who -> new AuthorizationDecision(who.isAuthenticated() && !LeavingAccount.is(who)))))
                .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults())
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler(forbidden))
                .build();
    }
}
