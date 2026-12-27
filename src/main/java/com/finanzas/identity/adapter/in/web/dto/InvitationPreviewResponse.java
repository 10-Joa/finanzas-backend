package com.finanzas.identity.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;

/** {@code handoverAt} solo aparece si quien acepta será el dueño más adelante. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record InvitationPreviewResponse(String workspaceName, String invitedBy, String role, String email,
                                        boolean hasAccount, Instant expiresAt, Instant handoverAt, List<String> otherWorkspaces) {
}
