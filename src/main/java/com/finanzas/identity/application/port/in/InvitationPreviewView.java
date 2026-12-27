package com.finanzas.identity.application.port.in;

import com.finanzas.identity.domain.Role;
import java.time.Instant;
import java.util.List;

/**
 * Resumen de una invitación para mostrarla antes de aceptarla. No lleva el token ni el id. {@code handoverAt}: con el rol OWNER,
 * cuándo será el dueño si no es al aceptar.
 */
public record InvitationPreviewView(String workspaceName, String invitedBy, Role role, String email,
                                    boolean hasAccount, Instant expiresAt, Instant handoverAt, List<String> otherWorkspaces) {
}
