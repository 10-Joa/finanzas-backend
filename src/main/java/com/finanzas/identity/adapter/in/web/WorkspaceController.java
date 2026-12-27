package com.finanzas.identity.adapter.in.web;

import com.finanzas.identity.adapter.in.web.dto.InvitationCreateRequest;
import com.finanzas.identity.adapter.in.web.dto.InvitationResponse;
import com.finanzas.identity.adapter.in.web.dto.MemberResponse;
import com.finanzas.identity.adapter.in.web.dto.PasswordRequest;
import com.finanzas.identity.adapter.in.web.dto.RoleUpdateRequest;
import com.finanzas.identity.adapter.in.web.dto.WorkspaceCreateRequest;
import com.finanzas.identity.adapter.in.web.dto.WorkspaceResponse;
import com.finanzas.identity.adapter.in.web.dto.WorkspaceSettingsRequest;
import com.finanzas.identity.adapter.in.web.dto.WorkspaceTransferRequest;
import com.finanzas.identity.adapter.in.web.mapper.WorkspaceWebMapper;
import com.finanzas.identity.application.port.in.CreateWorkspaceUseCase;
import com.finanzas.identity.application.port.in.DeleteWorkspaceUseCase;
import com.finanzas.identity.application.port.in.CreateWorkspaceUseCase.CreateWorkspaceCommand;
import com.finanzas.identity.application.port.in.GetWorkspaceQuery;
import com.finanzas.identity.application.port.in.InviteMemberUseCase;
import com.finanzas.identity.application.port.in.InviteMemberUseCase.InviteMemberCommand;
import com.finanzas.identity.application.port.in.ListWorkspacesQuery;
import com.finanzas.identity.application.port.in.ManageInvitationsUseCase;
import com.finanzas.identity.application.port.in.ManageMembersUseCase;
import com.finanzas.identity.application.port.in.UpdateWorkspaceSettingsUseCase;
import com.finanzas.identity.application.port.in.UpdateWorkspaceSettingsUseCase.UpdateSettingsCommand;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Adaptador de entrada HTTP de los tags Workspaces, Members e Invitations (rutas /workspaces/**). El espacio va en la
 * ruta, así que el permiso (miembro y rol) lo comprueba cada caso de uso, no el filtro de X-Workspace-Id.
 */
@RestController
@RequestMapping("/api/v1")
class WorkspaceController {

    private final ListWorkspacesQuery listWorkspaces;
    private final CreateWorkspaceUseCase createWorkspace;
    private final GetWorkspaceQuery getWorkspace;
    private final UpdateWorkspaceSettingsUseCase updateSettings;
    private final ManageMembersUseCase members;
    private final InviteMemberUseCase invite;
    private final ManageInvitationsUseCase invitations;
    private final DeleteWorkspaceUseCase deletion;

    WorkspaceController(ListWorkspacesQuery listWorkspaces, CreateWorkspaceUseCase createWorkspace,
                        GetWorkspaceQuery getWorkspace, UpdateWorkspaceSettingsUseCase updateSettings,
                        ManageMembersUseCase members, InviteMemberUseCase invite, ManageInvitationsUseCase invitations,
                        DeleteWorkspaceUseCase deletion) {
        this.listWorkspaces = listWorkspaces;
        this.createWorkspace = createWorkspace;
        this.getWorkspace = getWorkspace;
        this.updateSettings = updateSettings;
        this.members = members;
        this.invite = invite;
        this.invitations = invitations;
        this.deletion = deletion;
    }

    @GetMapping("/workspaces")
    Flux<WorkspaceResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return listWorkspaces.list(UserId.of(jwt.getSubject())).map(WorkspaceWebMapper::toResponse);
    }

    @PostMapping("/workspaces")
    @ResponseStatus(HttpStatus.CREATED)
    Mono<WorkspaceResponse> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody WorkspaceCreateRequest body) {
        return createWorkspace.create(UserId.of(jwt.getSubject()), new CreateWorkspaceCommand(body.name(),
                        body.baseCurrency(), body.timezone(), body.weekStartsOn(), body.cardAccountingMode(),
                        body.enabledModules()))
                .map(WorkspaceWebMapper::toResponse);
    }

    @GetMapping("/workspaces/{workspaceId}")
    Mono<WorkspaceResponse> get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID workspaceId) {
        return getWorkspace.get(UserId.of(jwt.getSubject()), new WorkspaceId(workspaceId))
                .map(WorkspaceWebMapper::toResponse);
    }

    @PutMapping("/workspaces/{workspaceId}/settings")
    Mono<WorkspaceResponse> settings(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID workspaceId,
                                     @Valid @RequestBody WorkspaceSettingsRequest body) {
        return updateSettings.update(UserId.of(jwt.getSubject()), new WorkspaceId(workspaceId),
                        new UpdateSettingsCommand(body.name(), body.baseCurrency(), body.timezone(), body.weekStartsOn(),
                                body.cardAccountingMode(), body.enabledModules()))
                .map(WorkspaceWebMapper::toResponse);
    }

    @PostMapping("/workspaces/{workspaceId}/deletion")
    Mono<WorkspaceResponse> requestDeletion(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID workspaceId, @Valid @RequestBody PasswordRequest body) {
        return deletion.request(UserId.of(jwt.getSubject()), new WorkspaceId(workspaceId), body.password()).map(WorkspaceWebMapper::toResponse);
    }

    @DeleteMapping("/workspaces/{workspaceId}/deletion")
    Mono<WorkspaceResponse> cancelDeletion(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID workspaceId) {
        return deletion.cancel(UserId.of(jwt.getSubject()), new WorkspaceId(workspaceId)).map(WorkspaceWebMapper::toResponse);
    }

    @PostMapping("/workspaces/{workspaceId}/transfer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> transfer(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID workspaceId, @Valid @RequestBody WorkspaceTransferRequest body) {
        return deletion.transfer(UserId.of(jwt.getSubject()), new WorkspaceId(workspaceId), body.password(), body.newOwnerId());
    }

    @PostMapping("/workspaces/{workspaceId}/leave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> leave(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID workspaceId, @Valid @RequestBody PasswordRequest body) {
        return deletion.leave(UserId.of(jwt.getSubject()), new WorkspaceId(workspaceId), body.password());
    }

    @GetMapping("/workspaces/{workspaceId}/members")
    Flux<MemberResponse> listMembers(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID workspaceId) {
        return members.list(UserId.of(jwt.getSubject()), new WorkspaceId(workspaceId)).map(WorkspaceWebMapper::toResponse);
    }

    @PutMapping("/workspaces/{workspaceId}/members/{userId}/role")
    Mono<MemberResponse> changeRole(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID workspaceId,
                                    @PathVariable UUID userId, @Valid @RequestBody RoleUpdateRequest body) {
        return members.changeRole(UserId.of(jwt.getSubject()), new WorkspaceId(workspaceId), new UserId(userId), body.role())
                .map(WorkspaceWebMapper::toResponse);
    }

    @DeleteMapping("/workspaces/{workspaceId}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> removeMember(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID workspaceId, @PathVariable UUID userId) {
        return members.remove(UserId.of(jwt.getSubject()), new WorkspaceId(workspaceId), new UserId(userId));
    }

    @GetMapping("/workspaces/{workspaceId}/invitations")
    Flux<InvitationResponse> listInvitations(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID workspaceId) {
        return invitations.listPending(UserId.of(jwt.getSubject()), new WorkspaceId(workspaceId))
                .map(WorkspaceWebMapper::toResponse);
    }

    @PostMapping("/workspaces/{workspaceId}/invitations")
    @ResponseStatus(HttpStatus.CREATED)
    Mono<InvitationResponse> invite(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID workspaceId,
                                    @Valid @RequestBody InvitationCreateRequest body) {
        return invite.invite(UserId.of(jwt.getSubject()), new WorkspaceId(workspaceId),
                        new InviteMemberCommand(body.email(), body.role(), !Boolean.FALSE.equals(body.sendEmail()), body.password()))
                .map(WorkspaceWebMapper::toResponse);
    }

    @DeleteMapping("/workspaces/{workspaceId}/invitations/{invitationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> revokeInvitation(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID workspaceId,
                                @PathVariable UUID invitationId) {
        return invitations.revoke(UserId.of(jwt.getSubject()), new WorkspaceId(workspaceId), invitationId);
    }
}
