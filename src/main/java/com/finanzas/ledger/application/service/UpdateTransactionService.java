package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.api.TransactionUpdateParticipant;
import com.finanzas.ledger.application.port.in.TransactionCommand;
import com.finanzas.ledger.application.port.in.UpdateTransactionUseCase;
import com.finanzas.ledger.application.port.out.TransactionRepository;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.DomainEventPublisher;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class UpdateTransactionService implements UpdateTransactionUseCase {

    private static final Logger log = LoggerFactory.getLogger(UpdateTransactionService.class);

    private final LedgerContext context;
    private final TransactionAssembler assembler;
    private final ProjectLinks projectLinks;
    private final TransactionRepository transactions;
    private final TransactionRunner txRunner;
    private final List<TransactionUpdateParticipant> participants;
    private final DomainEventPublisher events;
    private final Clock clock;
    private final ChangeLog changes;

    UpdateTransactionService(LedgerContext context, TransactionAssembler assembler, ProjectLinks projectLinks,
                             TransactionRepository transactions, TransactionRunner txRunner,
                             List<TransactionUpdateParticipant> participants, DomainEventPublisher events, Clock clock, ChangeLog changes) {
        this.context = context;
        this.assembler = assembler;
        this.projectLinks = projectLinks;
        this.transactions = transactions;
        this.txRunner = txRunner;
        this.participants = participants;
        this.events = events;
        this.clock = clock;
        this.changes = changes;
    }

    private record Change(Transaction before, Transaction after) {
    }

    private static void requireSame(Transaction current, Integer version) {
        if (version != null && version != current.version()) {
            throw new ConflictException("TRANSACTION_CHANGED",
                    "Este movimiento cambió mientras lo editabas. Vuelve a abrirlo para ver cómo quedó");
        }
    }

    /** Pasa de nuevo por todas las reglas (como un registro nuevo) y conserva id, autor, creación e idempotencia. */
    @Override
    public Mono<Transaction> update(WorkspaceAccess access, UUID transactionId, TransactionCommand command, Integer version) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId workspaceId = access.workspaceId();
            return context.forWorkspace(workspaceId).flatMap(ctx -> txRunner.inTransaction(
                            transactions.findByIdForUpdate(workspaceId, transactionId)
                                    .switchIfEmpty(Mono.error(() -> new NotFoundException("El movimiento")))
                                    .doOnNext(current -> requireSame(current, version))
                                    .flatMap(current -> assembler.draft(access, command, TransactionAssembler.Keep.of(current), ctx).flatMap(draft -> {
                                        Transaction revised = current.revise(draft, ctx.today(), ctx.base());
                                        return projectLinks.check(revised).then(Mono.defer(() -> transactions.update(revised)))
                                                .then(Flux.fromIterable(participants).concatMap(p -> p.onTransactionUpdated(access,
                                                        LedgerFacadeService.toRegistered(revised))).then())
                                                .then(Mono.defer(() -> changes.updated(access, "transaction", transactionId, current, revised)))
                                                .thenReturn(new Change(current, revised));
                                    }))))
                    .onErrorMap(DataIntegrityViolationException.class, TransactionConstraints::translate)
                    .doOnSuccess(change -> {
                        log.info("Movimiento actualizado user={} workspace={} movimiento={}",
                                access.userId().value(), workspaceId.value(), transactionId);
                        // Un pendiente que pasa a confirmado por edición cuenta como confirmación.
                        if (!change.before().isPosted() && change.after().isPosted()) {
                            TransactionEvents.posted(events, clock, change.after());
                        }
                    })
                    .map(Change::after);
        });
    }
}
