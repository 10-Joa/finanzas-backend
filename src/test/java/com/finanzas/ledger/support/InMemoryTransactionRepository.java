package com.finanzas.ledger.support;

import com.finanzas.ledger.application.port.out.TransactionRepository;
import com.finanzas.ledger.domain.MovementKey;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.ledger.domain.TransactionCursor;
import com.finanzas.ledger.domain.TransactionFilter;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Repositorio en memoria que imita el SQL real: orden (fecha, creación, id) descendente y cursor «estrictamente menor». */
public class InMemoryTransactionRepository implements TransactionRepository {

    private final List<Transaction> saved = new ArrayList<>();
    private final Set<UUID> deleted = new HashSet<>();
    private RuntimeException failNextSave;
    private Transaction raceWinner;

    public List<Transaction> all() {
        return saved;
    }

    public boolean isDeleted(UUID id) {
        return deleted.contains(id);
    }

    /** El próximo save falla con este error (por ejemplo, una violación de clave foránea). */
    public void failNextSaveWith(RuntimeException error) {
        failNextSave = error;
    }

    /** Simula la carrera: justo antes del próximo save, otra petición inserta {@code winner} con la misma clave de idempotencia. */
    public void raceWith(Transaction winner) {
        raceWinner = winner;
    }

    public void preload(Transaction t) {
        saved.add(t);
    }

    @Override
    public Mono<Transaction> save(Transaction t) {
        if (failNextSave != null) {
            RuntimeException e = failNextSave;
            failNextSave = null;
            return Mono.error(e);
        }
        if (raceWinner != null) {
            saved.add(raceWinner);
            raceWinner = null;
        }
        if (t.idempotency() != null && saved.stream().anyMatch(x -> x.workspaceId().equals(t.workspaceId())
                && x.idempotency() != null && x.idempotency().key().equals(t.idempotency().key()))) {
            return Mono.error(new DuplicateKeyException("ux_tx_idempotency"));
        }
        saved.add(t);
        return Mono.just(t);
    }

    @Override
    public Mono<Transaction> update(Transaction t) {
        saved.replaceAll(x -> x.id().equals(t.id()) ? t : x);
        return Mono.just(t);
    }

    @Override
    public Mono<Transaction> findById(WorkspaceId workspaceId, UUID id) {
        return Mono.justOrEmpty(saved.stream()
                .filter(t -> t.id().equals(id) && t.workspaceId().equals(workspaceId) && !deleted.contains(t.id())).findFirst());
    }

    @Override
    public Mono<Transaction> findByIdForUpdate(WorkspaceId workspaceId, UUID id) {
        return findById(workspaceId, id);
    }

    @Override
    public Mono<Transaction> findByIdempotencyKey(WorkspaceId workspaceId, String key) {
        return Mono.justOrEmpty(saved.stream().filter(t -> t.workspaceId().equals(workspaceId)
                && t.idempotency() != null && t.idempotency().key().equals(key)).findFirst());
    }

    @Override
    public Flux<UUID> findPlannedIds(WorkspaceId workspaceId, String keyPrefix) {
        return Flux.fromIterable(saved.stream().filter(t -> t.workspaceId().equals(workspaceId) && !t.isPosted() && !deleted.contains(t.id())
                && t.idempotency() != null && t.idempotency().key().startsWith(keyPrefix)).map(Transaction::id).toList());
    }

    @Override
    public Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at) {
        deleted.add(id);
        return Mono.empty();
    }

    @Override
    public Mono<Void> markAllDeleted(WorkspaceId workspaceId, List<UUID> ids, Instant at) {
        saved.stream().filter(t -> t.workspaceId().equals(workspaceId) && ids.contains(t.id())).forEach(t -> deleted.add(t.id()));
        return Mono.empty();
    }

    @Override
    public Mono<Transaction> findDeleted(WorkspaceId workspaceId, UUID id) {
        return Mono.justOrEmpty(saved.stream()
                .filter(t -> t.id().equals(id) && t.workspaceId().equals(workspaceId) && deleted.contains(t.id())).findFirst());
    }

    @Override
    public Mono<Void> restore(WorkspaceId workspaceId, UUID id) {
        return Mono.fromRunnable(() -> deleted.remove(id));
    }

    @Override
    public Flux<Transaction> findAllOfAccount(WorkspaceId workspaceId, UUID accountId) {
        return Flux.fromIterable(List.copyOf(saved)).filter(t -> t.workspaceId().equals(workspaceId) && !deleted.contains(t.id()))
                .filter(t -> accountId.equals(t.accountId()) || accountId.equals(t.toAccountId()));
    }

    @Override
    public Flux<MovementKey> findKeys(WorkspaceId workspaceId, LocalDate from, LocalDate to) {
        return Flux.fromIterable(saved).filter(t -> t.workspaceId().equals(workspaceId) && !deleted.contains(t.id()))
                .filter(t -> !t.date().isBefore(from) && !t.date().isAfter(to)).map(MovementKey::of);
    }

    @Override
    public Flux<Transaction> findPage(WorkspaceId workspaceId, TransactionFilter f, TransactionCursor after, int limit) {
        Comparator<Transaction> order = Comparator.comparing(Transaction::date).thenComparing(Transaction::createdAt)
                .thenComparing(Transaction::id).reversed();
        return Flux.fromIterable(saved.stream()
                .filter(t -> t.workspaceId().equals(workspaceId) && !deleted.contains(t.id()))
                .filter(t -> f.from() == null || !t.date().isBefore(f.from()))
                .filter(t -> f.to() == null || !t.date().isAfter(f.to()))
                .filter(t -> f.accountId() == null || List.of(t.accountId(), t.toAccountId() == null ? t.accountId() : t.toAccountId()).stream()
                        .anyMatch(id -> id.equals(f.accountId()) || id.equals(f.extraAccountId())))
                .filter(t -> f.categoryId() == null || f.categoryId().equals(t.categoryId()))
                .filter(t -> f.projectId() == null || f.projectId().equals(t.projectId()))
                .filter(t -> f.type() == null || f.type() == t.type())
                .filter(t -> f.status() == null || f.status() == t.status())
                .filter(t -> after == null || order.compare(t, cursorAsTransaction(after, t)) > 0)
                .sorted(order)
                .limit(limit)
                .toList());
    }

    /** Un movimiento «fantasma» en la posición del cursor, para reutilizar el mismo comparador. */
    private static Transaction cursorAsTransaction(TransactionCursor c, Transaction like) {
        return new Transaction(c.id(), like.workspaceId(), c.date(), like.type(), like.status(), like.amount(), like.accountId(),
                null, null, null, null, null, null, null, null, like.createdBy(), c.createdAt(), 0, null);
    }
}
