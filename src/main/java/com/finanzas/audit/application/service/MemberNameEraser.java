package com.finanzas.audit.application.service;

import com.finanzas.audit.application.port.out.AuditRepository;
import com.finanzas.identity.api.AccountErasureParticipant;
import com.finanzas.shared.domain.UserId;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Quien elimina su cuenta tampoco queda con su nombre en los historiales de los espacios de los que salió. */
@Component
class MemberNameEraser implements AccountErasureParticipant {

    private final AuditRepository entries;

    MemberNameEraser(AuditRepository entries) {
        this.entries = entries;
    }

    @Override
    public Mono<Void> onAccountErased(UserId userId, String newName) {
        return entries.renameMember(userId, newName);
    }
}
