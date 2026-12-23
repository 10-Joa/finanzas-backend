package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.api.TransactionDeletionParticipant;
import com.finanzas.ledger.application.port.in.DeleteTransactionUseCase;
import com.finanzas.ledger.application.port.out.TransactionRepository;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.NotFoundException;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class DeleteTransactionService implements DeleteTransactionUseCase {

    private static final Logger log = LoggerFactory.getLogger(DeleteTransactionService.class);

    private final TransactionRepository transactions;
    private final TransactionRunner txRunner;
    private final List<TransactionDeletionParticipant> participants;
    private final Clock clock;
    private final ChangeLog changes;

    DeleteTransactionService(TransactionRepository transactions, TransactionRunner txRunner,
                             List<TransactionDeletionParticipant> participants, Clock clock, ChangeLog changes) {
        this.transactions = transactions;
        this.txRunner = txRunner;
        this.participants = participants;
        this.clock = clock;
        this.changes = changes;
    }

    @Override
    public Mono<Void> delete(WorkspaceAccess access, UUID transactionId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return txRunner.inTransaction(transactions.findByIdForUpdate(access.workspaceId(), transactionId)
                            .switchIfEmpty(Mono.error(() -> new NotFoundException("El movimiento")))
                            .flatMap(movement -> transactions.markDeleted(access.workspaceId(), transactionId, clock.instant())
                                    .then(Mono.defer(() -> changes.deleted(access, "transaction", transactionId, movement))))
                            .then(Flux.fromIterable(participants)
                                    .concatMap(p -> p.onTransactionDeleted(access, transactionId))
                                    .then()))
                    .doOnSuccess(done -> log.info("Movimiento eliminado user={} workspace={} movimiento={}",
                            access.userId().value(), access.workspaceId().value(), transactionId));
        });
    }
}
