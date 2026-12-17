package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.InvitationPreviewView;
import com.finanzas.identity.application.port.in.PreviewInvitationQuery;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class PreviewInvitationService implements PreviewInvitationQuery {

    private final InvitationLookup lookup;

    PreviewInvitationService(InvitationLookup lookup) {
        this.lookup = lookup;
    }

    @Override
    public Mono<InvitationPreviewView> preview(String token) {
        return lookup.pendingByToken(token)
                .flatMap(lookup::details)
                .switchIfEmpty(Mono.error(InvitationLookup::invalidToken));
    }
}
