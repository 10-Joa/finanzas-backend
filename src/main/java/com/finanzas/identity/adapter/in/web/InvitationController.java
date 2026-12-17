package com.finanzas.identity.adapter.in.web;

import com.finanzas.identity.adapter.in.web.dto.InvitationPreviewResponse;
import com.finanzas.identity.adapter.in.web.dto.InvitationTokenRequest;
import com.finanzas.identity.adapter.in.web.dto.WorkspaceResponse;
import com.finanzas.identity.adapter.in.web.mapper.WorkspaceWebMapper;
import com.finanzas.identity.application.port.in.AcceptInvitationUseCase;
import com.finanzas.identity.application.port.in.DeclineInvitationUseCase;
import com.finanzas.identity.application.port.in.ListMyInvitationsQuery;
import com.finanzas.identity.application.port.in.PreviewInvitationQuery;
import com.finanzas.shared.domain.UserId;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Adaptador de entrada HTTP de la parte del invitado: ver, aceptar o rechazar una invitación con su token y listar las
 * pendientes de mi correo. preview y decline son públicos (SecurityConfig); accept y /me/invitations exigen sesión.
 */
@RestController
@RequestMapping("/api/v1")
class InvitationController {

    private final PreviewInvitationQuery preview;
    private final AcceptInvitationUseCase accept;
    private final DeclineInvitationUseCase decline;
    private final ListMyInvitationsQuery myInvitations;

    InvitationController(PreviewInvitationQuery preview, AcceptInvitationUseCase accept,
                         DeclineInvitationUseCase decline, ListMyInvitationsQuery myInvitations) {
        this.preview = preview;
        this.accept = accept;
        this.decline = decline;
        this.myInvitations = myInvitations;
    }

    @PostMapping("/invitations/preview")
    Mono<InvitationPreviewResponse> preview(@Valid @RequestBody InvitationTokenRequest body) {
        return preview.preview(body.token()).map(WorkspaceWebMapper::toResponse);
    }

    @PostMapping("/invitations/accept")
    Mono<WorkspaceResponse> accept(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody InvitationTokenRequest body) {
        return accept.accept(UserId.of(jwt.getSubject()), body.token()).map(WorkspaceWebMapper::toResponse);
    }

    @PostMapping("/invitations/decline")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> decline(@Valid @RequestBody InvitationTokenRequest body) {
        return decline.decline(body.token());
    }

    @GetMapping("/me/invitations")
    Flux<InvitationPreviewResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return myInvitations.list(UserId.of(jwt.getSubject())).map(WorkspaceWebMapper::toResponse);
    }
}
