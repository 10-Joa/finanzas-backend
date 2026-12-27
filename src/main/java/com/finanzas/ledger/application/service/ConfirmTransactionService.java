package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.application.port.in.ConfirmTransactionUseCase;
import com.finanzas.ledger.application.port.out.TransactionRepository;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.DomainEventPublisher;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.ChangeSet;
import com.finanzas.shared.domain.NotFoundException;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class ConfirmTransactionService implements ConfirmTransactionUseCase {

    private static final Logger log = LoggerFactory.getLogger(ConfirmTransactionService.class);

    private final LedgerContext context;
    private final TransactionRepository transactions;
    private final TransactionRunner txRunner;
    private final DomainEventPublisher events;
    private final Clock clock;
    private final ChangeLog changes;

    ConfirmTransactionService(LedgerContext context, TransactionRepository transactions, TransactionRunner txRunner,
                              DomainEventPublisher events, Clock clock, ChangeLog changes) {
        this.context = context;
        this.transactions = transactions;
        this.txRunner = txRunner;
        this.events = events;
        this.clock = clock;
        this.changes = changes;
    }

    @Override
    public Mono<Transaction> confirm(WorkspaceAccess access, UUID transactionId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return context.forWorkspace(access.workspaceId()).flatMap(ctx -> txRunner.inTransaction(
                            transactions.findByIdForUpdate(access.workspaceId(), transactionId)
                                    .switchIfEmpty(Mono.error(() -> new NotFoundException("El movimiento")))
                                    .flatMap(current -> transactions.update(current.confirm(ctx.today()))
                                            .flatMap(confirmed -> changes.record(access.workspaceId(), access.userId(), "transaction",
                                                    transactionId, "CONFIRM", ChangeSet.identified(current, confirmed)).thenReturn(confirmed)))))
                    .doOnSuccess(confirmed -> {
                        log.info("Movimiento confirmado user={} workspace={} movimiento={}",
                                access.userId().value(), access.workspaceId().value(), transactionId);
                        TransactionEvents.posted(events, clock, confirmed);
                    });
        });
    }
}
