package com.finanzas.ledger.application.port.out;

import com.finanzas.ledger.domain.MovementKey;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.ledger.domain.TransactionCursor;
import com.finanzas.ledger.domain.TransactionFilter;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Toda consulta lleva el espacio: un movimiento de otro espacio no existe para quien pregunta. */
public interface TransactionRepository {

    Mono<Transaction> save(Transaction transaction);

    Mono<Transaction> update(Transaction transaction);

    /** El movimiento, o vacío si no existe en el espacio o está borrado. */
    Mono<Transaction> findById(WorkspaceId workspaceId, UUID id);

    /** Como {@link #findById}, y lo reserva hasta terminar la transacción: para cambiarlo sin pisar lo que haga otra persona. */
    Mono<Transaction> findByIdForUpdate(WorkspaceId workspaceId, UUID id);

    /** El movimiento de esa clave de idempotencia, BORRADO O NO (la clave sigue consumida), o vacío. */
    Mono<Transaction> findByIdempotencyKey(WorkspaceId workspaceId, String key);

    /** Los pendientes no borrados cuya clave de idempotencia empieza así. */
    Flux<UUID> findPlannedIds(WorkspaceId workspaceId, String keyPrefix);

    /** Borrado lógico. */
    Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at);

    /** Borrado lógico de varios a la vez. */
    Mono<Void> markAllDeleted(WorkspaceId workspaceId, List<UUID> ids, Instant at);

    /** Un movimiento borrado (y lo reserva hasta terminar la transacción), o vacío si no existe en el espacio o no está borrado. */
    Mono<Transaction> findDeleted(WorkspaceId workspaceId, UUID id);

    /** Deshace el borrado lógico. */
    Mono<Void> restore(WorkspaceId workspaceId, UUID id);

    /** Los no borrados en que la cuenta es origen o destino, del más antiguo al más reciente. */
    Flux<Transaction> findAllOfAccount(WorkspaceId workspaceId, UUID accountId);

    /** Fecha, monto y nota de los movimientos no borrados entre dos fechas (ambas incluidas). */
    Flux<MovementKey> findKeys(WorkspaceId workspaceId, LocalDate from, LocalDate to);

    /**
     * Hasta {@code limit} movimientos no borrados, del más reciente al más antiguo (fecha, creación, id), que cumplan
     * el filtro y vengan DESPUÉS de {@code after} (null = desde el principio).
     */
    Flux<Transaction> findPage(WorkspaceId workspaceId, TransactionFilter filter, TransactionCursor after, int limit);
}
