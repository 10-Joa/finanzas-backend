package com.finanzas.identity.domain;

import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Invitación a un espacio con un rol. Con OWNER, quien la acepta se queda con el espacio (ADR 0037). Solo se guarda el hash del token. Está pendiente mientras no se
 * haya aceptado, revocado (o rechazado) ni vencido. El rechazo del invitado se registra como revocación.
 */
public record Invitation(UUID id, WorkspaceId workspaceId, EmailAddress email, Role role, String tokenHash,
                         Instant expiresAt, Instant acceptedAt, Instant revokedAt, UserId invitedBy, Instant createdAt) {

    /** Vigencia de una invitación. */
    public static final Duration VALIDITY = Duration.ofDays(7);

    public Invitation {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(email, "email");
        Objects.requireNonNull(tokenHash, "tokenHash");
        Objects.requireNonNull(expiresAt, "expiresAt");
        Objects.requireNonNull(invitedBy, "invitedBy");
        Objects.requireNonNull(role, "role");
    }

    public static Invitation issue(WorkspaceId workspaceId, EmailAddress email, Role role, String tokenHash,
                                   UserId invitedBy, Instant now) {
        return new Invitation(UUID.randomUUID(), workspaceId, email, role, tokenHash, now.plus(VALIDITY), null, null,
                invitedBy, now);
    }

    /** Para quedarse con el espacio cuando su dueño elimine su cuenta: vale hasta ese día. */
    public static Invitation forHeir(UUID id, WorkspaceId workspaceId, EmailAddress email, String tokenHash, UserId owner, Instant now, Instant until) {
        return new Invitation(id, workspaceId, email, Role.OWNER, tokenHash, until, null, null, owner, now);
    }

    public boolean givesOwnership() {
        return role == Role.OWNER;
    }

    public boolean isPending(Instant now) {
        return acceptedAt == null && revokedAt == null && now.isBefore(expiresAt);
    }

    public Invitation accepted(Instant now) {
        requirePending(now);
        return new Invitation(id, workspaceId, email, role, tokenHash, expiresAt, now, revokedAt, invitedBy, createdAt);
    }

    public Invitation revoked(Instant now) {
        requirePending(now);
        return new Invitation(id, workspaceId, email, role, tokenHash, expiresAt, acceptedAt, now, invitedBy, createdAt);
    }

    private void requirePending(Instant now) {
        if (!isPending(now)) {
            throw new IllegalStateException("La invitación ya no está pendiente");
        }
    }
}
