package com.finanzas.identity.application.port.in;

import com.finanzas.identity.domain.Role;
import java.time.Instant;

/** Resumen de una invitación para mostrarla antes de aceptarla. No lleva el token ni el id. */
public record InvitationPreviewView(String workspaceName, String invitedBy, Role role, String email,
                                    boolean hasAccount, Instant expiresAt) {
}
