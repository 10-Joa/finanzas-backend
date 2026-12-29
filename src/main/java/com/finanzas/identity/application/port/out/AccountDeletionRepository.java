package com.finanzas.identity.application.port.out;

import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.PromisedSpace;
import com.finanzas.identity.domain.SpaceDecision;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Eliminar una cuenta o un espacio: primero queda programada y, pasado el plazo, se borra. */
public interface AccountDeletionRepository {

    /** Programa la eliminación. Si ya había una, reemplaza sus decisiones; la fecha nunca se adelanta. */
    Mono<Void> schedule(UserId userId, Instant at, List<SpaceDecision> decisions);

    Mono<Void> cancel(UserId userId);

    /** Mueve la fecha a {@code at} si era anterior, y con ella el plazo de las invitaciones a quedarse con un espacio. Si ya no se está eliminando, no hace nada. */
    Mono<Void> postpone(UserId userId, Instant at);

    Flux<SpaceDecision> decisions(UserId userId);

    /** Los espacios que iban a pasar a esta persona, mientras siga en ellos. */
    Flux<PromisedSpace> promisedTo(UserId heir);

    /** Los que iban a pasar a quien tiene ese correo si aceptaba la invitación, que sigue sin responder. */
    Flux<PromisedSpace> promisedTo(EmailAddress invited);

    /**
     * Las que vencieron sin que se les recordara, porque el servidor estaba apagado, pasan a {@code at}: así aún se les avisa.
     * Solo si hay un correo confirmado al que escribir. Devuelve cuántas.
     */
    Mono<Long> giveTimeToRemind(Instant now, Instant at);

    /** Las cuentas que se eliminan entre {@code now} y {@code until} y a las que aún no se les recordó. */
    Flux<UserId> findToRemind(Instant now, Instant until);

    Mono<Void> markReminded(UserId userId, Instant at);

    /** El espacio que iba a pasar a quien aceptara esa invitación, si su dueño sigue eliminando su cuenta. */
    Flux<PromisedSpace> promisedBy(UUID invitationId);

    /** Aceptó: ya se sabe quién se queda con el espacio. */
    Mono<Void> heirAccepted(UUID invitationId, UserId heir);

    /** Las cuentas cuyo plazo ya pasó, la más antigua primero. */
    Flux<UserId> findDue(Instant now);

    Mono<Void> scheduleWorkspace(WorkspaceId workspaceId, Instant at);

    Mono<Void> cancelWorkspace(WorkspaceId workspaceId);

    /** El espacio cambia de dueño: olvida lo que el anterior había decidido. */
    Mono<Void> forgetWorkspace(WorkspaceId workspaceId);

    /** Los espacios cuyo plazo ya pasó, el más antiguo primero. */
    Flux<WorkspaceId> findDueWorkspaces(Instant now);

    /** {@code false} si su dueño lo conservó en el último momento. */
    Mono<Boolean> deleteWorkspaceIfDue(WorkspaceId workspaceId, Instant now);

    /** Borra de verdad el espacio con todo lo que contiene. */
    Mono<Void> deleteWorkspace(WorkspaceId workspaceId);

    /**
     * Sustituye sus datos por los de {@code erased} y borra sus sesiones, sus enlaces, sus membresías y las invitaciones
     * que recibió. Las que envió y siguen pendientes dejan de servir.
     */
    Mono<Void> erase(User before, User erased, Instant now);
}
