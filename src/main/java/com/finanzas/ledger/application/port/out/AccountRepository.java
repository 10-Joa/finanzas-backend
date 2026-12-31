package com.finanzas.ledger.application.port.out;

import com.finanzas.ledger.domain.Account;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Toda consulta lleva el espacio: una cuenta de otro espacio no existe para quien pregunta. */
public interface AccountRepository {

    Mono<Account> save(Account account);

    Mono<Account> update(Account account);

    /** La cuenta, o vacío si no existe en el espacio o fue borrada. */
    Mono<Account> findById(WorkspaceId workspaceId, UUID id);

    /** Como {@link #findById}, y hasta terminar la transacción nadie puede borrarla ni cambiarla: para registrar en ella. */
    Mono<Account> findByIdForShare(WorkspaceId workspaceId, UUID id);

    /** Como {@link #findById}, y hasta terminar la transacción nadie puede registrar en ella: para borrarla o cambiarla. */
    Mono<Account> findByIdForUpdate(WorkspaceId workspaceId, UUID id);

    /** La cuenta de la segunda moneda de una tarjeta, también archivada; o vacío si no tiene. */
    Mono<Account> findExtraOf(WorkspaceId workspaceId, UUID cardId);

    /** En el orden de creación; nunca las borradas. */
    Flux<Account> findAll(WorkspaceId workspaceId, boolean includeArchived);

    /** ¿Hay otra cuenta (no borrada, archivadas incluidas) con su nombre, tipo y moneda? Ver {@link Account#looksLike}. */
    Mono<Boolean> existsLike(Account account);

    /** Borrado lógico. */
    Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at);
}
