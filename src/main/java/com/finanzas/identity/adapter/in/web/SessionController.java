package com.finanzas.identity.adapter.in.web;

import com.finanzas.identity.adapter.in.web.dto.SessionResponse;
import com.finanzas.identity.application.port.in.ManageSessionsUseCase;
import com.finanzas.shared.domain.UserId;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de entrada HTTP: las sesiones abiertas de la persona. La sesión actual sale del token ({@code sid}). */
@RestController
@RequestMapping("/api/v1/me/sessions")
class SessionController {

    private final ManageSessionsUseCase sessions;

    SessionController(ManageSessionsUseCase sessions) {
        this.sessions = sessions;
    }

    @GetMapping
    Flux<SessionResponse> list(@AuthenticationPrincipal Jwt jwt) {
        UUID current = currentSession(jwt);
        return sessions.list(UserId.of(jwt.getSubject())).map(session -> SessionResponse.of(session, current));
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> closeOthers(@AuthenticationPrincipal Jwt jwt) {
        return sessions.closeOthers(UserId.of(jwt.getSubject()), currentSession(jwt));
    }

    @DeleteMapping("/{sessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> close(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID sessionId) {
        return sessions.close(UserId.of(jwt.getSubject()), sessionId);
    }

    private static UUID currentSession(Jwt jwt) {
        return UUID.fromString(jwt.getClaimAsString("sid"));
    }
}
