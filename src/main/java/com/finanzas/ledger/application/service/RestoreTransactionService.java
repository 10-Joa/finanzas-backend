package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.api.TransactionOwner;
import com.finanzas.ledger.application.port.in.RestoreTransactionUseCase;
import com.finanzas.ledger.application.port.in.TransactionCommand;
import com.finanzas.ledger.application.port.out.TransactionRepository;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.DomainEventPublisher;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.ChangeSet;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Vuelve tal como estaba, si lo que usa (cuentas, categoría, proyecto) sigue existiendo; archivado también vale. */
@Service
class RestoreTransactionService implements RestoreTransactionUseCase {

    private static final Logger log = LoggerFactory.getLogger(RestoreTransactionService.class);

    private final TransactionRepository transactions;
    private final TransactionAssembler assembler;
    private final ProjectLinks projectLinks;
    private final LedgerContext context;
    private final List<TransactionOwner> owners;
    private final TransactionRunner tx;
    private final DomainEventPublisher events;
    private final Clock clock;
    private final ChangeLog changes;

    RestoreTransactionService(TransactionRepository transactions, TransactionAssembler assembler, ProjectLinks projectLinks,
                              LedgerContext context, List<TransactionOwner> owners, TransactionRunner tx,
                              DomainEventPublisher events, Clock clock, ChangeLog changes) {
        this.transactions = transactions;
        this.assembler = assembler;
        this.projectLinks = projectLinks;
        this.context = context;
        this.owners = owners;
        this.tx = tx;
        this.events = events;
        this.clock = clock;
        this.changes = changes;
    }

    @Override
    public Mono<Transaction> restore(WorkspaceAccess access, UUID transactionId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId ws = access.workspaceId();
            return tx.inTransaction(transactions.findDeleted(ws, transactionId)
                            .switchIfEmpty(Mono.error(() -> new NotFoundException("El movimiento borrado")))
                            .flatMap(movement -> requireRestorable(access, movement)
                                    .then(Mono.defer(() -> transactions.restore(ws, transactionId)))
                                    .then(Mono.defer(() -> changes.record(ws, access.userId(), "transaction", transactionId, "RESTORE",
                                            ChangeSet.between(null, movement))))
                                    .then(Mono.defer(() -> transactions.findById(ws, transactionId)))))
                    .doOnSuccess(restored -> {
                        log.info("Movimiento restaurado user={} workspace={} movimiento={}", access.userId().value(), ws.value(),
                                transactionId);
                        if (restored.isPosted()) {
                            TransactionEvents.posted(events, clock, restored);
                        }
                    });
        });
    }

    private Mono<Void> requireRestorable(WorkspaceAccess access, Transaction t) {
        String key = t.idempotency() == null ? null : t.idempotency().key();
        TransactionCommand same = new TransactionCommand(t.type().name(), t.date(), t.amount().amount(), t.accountId(),
                t.status().name(), t.toAccountId(), t.toAmount() == null ? null : t.toAmount().amount(), t.exchangeRate(),
                t.categoryId(), t.note(), t.projectId(), t.projectItemId());
        return Flux.fromIterable(owners).concatMap(owner -> owner.owns(t.workspaceId(), t.id(), key)).any(owned -> owned)
                .flatMap(owned -> owned
                        ? Mono.<Void>error(new ConflictException("TRANSACTION_NOT_RESTORABLE",
                        "Es el pago de una cuota, el aporte de una meta o parte de una importación deshecha: vuelve a hacerlo desde ahí"))
                        : context.forWorkspace(t.workspaceId())
                        .flatMap(ctx -> assembler.draft(access, same, TransactionAssembler.Keep.of(t), ctx))
                        .then(projectLinks.check(t)));
    }
}
