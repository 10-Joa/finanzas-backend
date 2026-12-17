package com.finanzas.identity.application.port.in;

import reactor.core.publisher.Mono;

/** Muestra una invitación a partir de su token (público). Token inexistente, vencido, usado o revocado: 404 igual. */
public interface PreviewInvitationQuery {

    Mono<InvitationPreviewView> preview(String token);
}
