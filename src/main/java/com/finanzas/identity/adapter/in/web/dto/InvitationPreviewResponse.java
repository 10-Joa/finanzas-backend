package com.finanzas.identity.adapter.in.web.dto;

import java.time.Instant;

public record InvitationPreviewResponse(String workspaceName, String invitedBy, String role, String email,
                                        boolean hasAccount, Instant expiresAt) {
}
