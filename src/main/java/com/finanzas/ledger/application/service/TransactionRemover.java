package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.api.TransactionDeletionParticipant;
import com.finanzas.ledger.application.port.out.TransactionRepository;
import com.finanzas.shared.application.ChangeLog;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Borra un movimiento, lo anota en el historial y avisa a los módulos que dependen de él. Va dentro de una transacción. */
@Component
class TransactionRemover {

    private final TransactionRepository transactions;
    private final List<TransactionDeletionParticipant> participants;
    private final Clock clock;
    private final ChangeLog changes;

    TransactionRemover(TransactionRepository transactions, List<TransactionDeletionParticipant> participants, Clock clock,
                       ChangeLog changes) {
        this.transactions = transactions;
        this.participants = participants;
        this.clock = clock;
        this.changes = changes;
    }

    /** {@code false} si no existe en el espacio o ya estaba borrado. */
    Mono<Boolean> remove(WorkspaceAccess access, UUID transactionId) {
        return transactions.findByIdForUpdate(access.workspaceId(), transactionId)
                .flatMap(movement -> transactions.markDeleted(access.workspaceId(), transactionId, clock.instant())
                        .then(Mono.defer(() -> changes.deleted(access, "transaction", transactionId, movement)))
                        .then(Flux.fromIterable(participants)
                                .concatMap(p -> p.onTransactionDeleted(access, transactionId))
                                .then())
                        .thenReturn(true))
                .defaultIfEmpty(false);
    }
}
