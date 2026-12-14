package com.finanzas.identity.domain;

import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;

/** Pertenencia de una persona a un espacio con un rol. */
public record Membership(UserId userId, WorkspaceId workspaceId, Role role) {
}
