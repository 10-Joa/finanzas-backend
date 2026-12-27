package com.finanzas.identity.adapter.in.web.mapper;

import com.finanzas.identity.adapter.in.web.dto.InvitationPreviewResponse;
import com.finanzas.identity.adapter.in.web.dto.InvitationResponse;
import com.finanzas.identity.adapter.in.web.dto.MemberResponse;
import com.finanzas.identity.adapter.in.web.dto.WorkspaceResponse;
import com.finanzas.identity.application.port.in.InvitationPreviewView;
import com.finanzas.identity.application.port.in.InvitationView;
import com.finanzas.identity.application.port.in.WorkspaceView;
import com.finanzas.identity.domain.Invitation;
import com.finanzas.identity.domain.Member;
import com.finanzas.identity.domain.Workspace;

/** Convierte los resultados de los casos de uso de espacios, miembros e invitaciones en las respuestas del contrato. */
public final class WorkspaceWebMapper {

    private WorkspaceWebMapper() {
    }

    public static WorkspaceResponse toResponse(WorkspaceView view) {
        Workspace w = view.workspace();
        return new WorkspaceResponse(w.id().value(), w.name(), w.baseCurrency().getCurrencyCode(), w.timezone().getId(),
                w.weekStartsOn().name(), w.cardAccountingMode().name(),
                w.enabledModules().stream().map(Enum::name).toList(), view.role().name(),
                w.deletion() == null ? null : w.deletion().at(), w.deletion() == null ? null : w.deletion().reason().name());
    }

    public static MemberResponse toResponse(Member member) {
        return new MemberResponse(member.userId().value(), member.name(), member.email().value(), member.role().name(), member.leaving());
    }

    public static InvitationResponse toResponse(InvitationView view) {
        Invitation i = view.invitation();
        return new InvitationResponse(i.id(), i.email().value(), i.role().name(), i.expiresAt(), i.acceptedAt(),
                i.revokedAt(), view.link(), view.emailSent());
    }

    public static InvitationPreviewResponse toResponse(InvitationPreviewView view) {
        return new InvitationPreviewResponse(view.workspaceName(), view.invitedBy(), view.role().name(), view.email(),
                view.hasAccount(), view.expiresAt(), view.handoverAt(),
                view.otherWorkspaces().isEmpty() ? null : view.otherWorkspaces());
    }
}
