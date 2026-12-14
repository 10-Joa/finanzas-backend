package com.finanzas.bootstrap;

import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.shared.web.ProblemJsonWriter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;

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
        "/actuator/health", "/actuator/health/**", "/actuator/info",
        "/swagger-ui.html", "/swagger-ui/**", "/openapi.yaml", "/v3/api-docs/**", "/webjars/**"
    };

    @Bean
    SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        ServerAuthenticationEntryPoint unauthorized = (exchange, e) -> ProblemJsonWriter.write(exchange,
                HttpStatus.UNAUTHORIZED, "No autenticado", "El token falta, venció o no es válido", "AUTH_TOKEN_INVALID");
        ServerAccessDeniedHandler forbidden = (exchange, e) -> ProblemJsonWriter.write(exchange,
                HttpStatus.FORBIDDEN, "Sin permiso", "No tienes permiso para esta acción", "ROLE_INSUFFICIENT");
        return http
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
                        .pathMatchers(HttpMethod.GET, PUBLIC_GET).permitAll()
                        .anyExchange().authenticated())
                .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults())
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler(forbidden))
                .build();
    }
}
