package com.finanzas.identity.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cuerpo de POST /workspaces/{id}/invitations. sendEmail es opcional: sin él (o en true) se envía el correo. */
public record InvitationCreateRequest(@NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 10) String role,
                                      Boolean sendEmail) {
}
