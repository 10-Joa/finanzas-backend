package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.application.port.in.DeleteTransactionUseCase;
import com.finanzas.ledger.application.port.out.TransactionRepository;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.NotFoundException;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class DeleteTransactionService implements DeleteTransactionUseCase {

    private static final Logger log = LoggerFactory.getLogger(DeleteTransactionService.class);

    private final TransactionRepository transactions;
    private final TransactionRunner txRunner;
    private final Clock clock;

    DeleteTransactionService(TransactionRepository transactions, TransactionRunner txRunner, Clock clock) {
        this.transactions = transactions;
        this.txRunner = txRunner;
        this.clock = clock;
    }

    @Override
    public Mono<Void> delete(WorkspaceAccess access, UUID transactionId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return txRunner.inTransaction(transactions.findById(access.workspaceId(), transactionId)
                            .switchIfEmpty(Mono.error(() -> new NotFoundException("El movimiento")))
                            .flatMap(movement -> transactions.markDeleted(access.workspaceId(), transactionId, clock.instant())))
                    .doOnSuccess(done -> log.info("Movimiento eliminado user={} workspace={} movimiento={}",
                            access.userId().value(), access.workspaceId().value(), transactionId));
        });
    }
}
