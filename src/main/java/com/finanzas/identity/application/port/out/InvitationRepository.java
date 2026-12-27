package com.finanzas.identity.application.port.out;

import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.Invitation;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** En la base solo existe el hash del token; el token en claro no se guarda nunca. */
public interface InvitationRepository {

    Mono<Invitation> save(Invitation invitation);

    /** Una invitación de ese espacio (en cualquier estado), o vacío si no existe en él. */
    Mono<Invitation> findById(WorkspaceId workspaceId, UUID id);

    /** La invitación de ese token (en cualquier estado). El llamador decide si está pendiente. */
    Mono<Invitation> findByTokenHash(String tokenHash);

    /** ¿Hay una pendiente (sin aceptar, sin revocar y sin vencer) para ese correo en el espacio? */
    Mono<Boolean> existsPendingByEmail(WorkspaceId workspaceId, EmailAddress email, Instant now);

    /** Cierra las vencidas de ese correo en el espacio, para poder invitarlo otra vez. */
    Mono<Void> revokeExpired(WorkspaceId workspaceId, EmailAddress email, Instant now);

    /** Pendientes del espacio, la más reciente primero. */
    Flux<Invitation> listPending(WorkspaceId workspaceId, Instant now);

    /** Pendientes dirigidas a un correo, en cualquier espacio, la más reciente primero. */
    Flux<Invitation> findPendingByEmail(EmailAddress email, Instant now);

    /**
     * Acepta la invitación SOLO si sigue pendiente. Devuelve true si esta llamada la consumió y false si ya no estaba
     * pendiente (alguien la usó antes): así un token sirve una sola vez aunque lleguen dos aceptaciones a la vez.
     */
    Mono<Boolean> markAccepted(UUID id, Instant at);

    /** Revoca (o registra el rechazo del invitado) SOLO si sigue pendiente. Devuelve true si esta llamada la consumió. */
    Mono<Boolean> markRevoked(UUID id, Instant at);

    /** Anula las que daban el espacio: se eligió otra cosa. */
    default Mono<Void> revokeForOwner(WorkspaceId workspaceId, Instant at) {
        return listPending(workspaceId, at).filter(Invitation::givesOwnership)
                .concatMap(invitation -> markRevoked(invitation.id(), at)).then();
    }

    /** Anula todas las pendientes de un espacio que se va a borrar o a cambiar de dueño. */
    Mono<Void> revokeAll(WorkspaceId workspaceId, Instant at);
}
