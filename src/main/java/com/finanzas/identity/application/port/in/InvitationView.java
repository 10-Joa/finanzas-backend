package com.finanzas.identity.application.port.in;

import com.finanzas.identity.domain.Invitation;

/** Una invitación. El enlace ({@code link}) solo viene al crearla: en la base únicamente existe el hash del token. */
public record InvitationView(Invitation invitation, String link, Boolean emailSent) {
}
