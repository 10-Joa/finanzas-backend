package com.finanzas.identity.application.port.in;

import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import reactor.core.publisher.Mono;

/** Invita a alguien a un espacio con un rol. Solo el dueño. Devuelve el enlace para correo, WhatsApp o copiar. */
public interface InviteMemberUseCase {

    Mono<InvitationView> invite(UserId actor, WorkspaceId workspaceId, InviteMemberCommand command);

    /**
     * role llega como texto. OWNER pasa el espacio a quien acepte y exige la contraseña. Con sendEmail en false no se envía el correo y solo se devuelve el
     * enlace (para compartirlo por WhatsApp o copiarlo).
     */
    record InviteMemberCommand(String email, String role, boolean sendEmail, String password) {

        public InviteMemberCommand(String email, String role) {
            this(email, role, true, null);
        }

        public InviteMemberCommand(String email, String role, boolean sendEmail) {
            this(email, role, sendEmail, null);
        }
    }
}
