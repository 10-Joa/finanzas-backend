package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.application.port.in.DeleteTransactionUseCase;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.NotFoundException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class DeleteTransactionService implements DeleteTransactionUseCase {

    private static final Logger log = LoggerFactory.getLogger(DeleteTransactionService.class);

    private final TransactionRemover remover;
    private final TransactionRunner tx;

    DeleteTransactionService(TransactionRemover remover, TransactionRunner tx) {
        this.remover = remover;
        this.tx = tx;
    }

    @Override
    public Mono<Void> delete(WorkspaceAccess access, UUID transactionId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return tx.inTransaction(remover.remove(access, transactionId).flatMap(removed -> removed
                            ? Mono.<Void>empty()
                            : Mono.<Void>error(new NotFoundException("El movimiento"))))
                    .doOnSuccess(done -> log.info("Movimiento eliminado user={} workspace={} movimiento={}",
                            access.userId().value(), access.workspaceId().value(), transactionId));
        });
    }
}
