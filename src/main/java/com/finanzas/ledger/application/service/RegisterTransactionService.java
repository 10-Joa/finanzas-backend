package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.application.port.in.RegisterTransactionUseCase;
import com.finanzas.ledger.application.port.in.TransactionCommand;
import com.finanzas.ledger.application.port.out.TransactionRepository;
import com.finanzas.ledger.domain.Idempotency;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.DomainEventPublisher;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class RegisterTransactionService implements RegisterTransactionUseCase {

    private static final Logger log = LoggerFactory.getLogger(RegisterTransactionService.class);

    private final LedgerContext context;
    private final TransactionAssembler assembler;
    private final ProjectLinks projectLinks;
    private final TransactionRepository transactions;
    private final TransactionRunner txRunner;
    private final DomainEventPublisher events;
    private final Clock clock;
    private final ChangeLog changes;

    RegisterTransactionService(LedgerContext context, TransactionAssembler assembler, ProjectLinks projectLinks,
                               TransactionRepository transactions, TransactionRunner txRunner,
                               DomainEventPublisher events, Clock clock, ChangeLog changes) {
        this.context = context;
        this.assembler = assembler;
        this.projectLinks = projectLinks;
        this.transactions = transactions;
        this.txRunner = txRunner;
        this.events = events;
        this.clock = clock;
        this.changes = changes;
    }

    @Override
    public Mono<Transaction> register(WorkspaceAccess access, TransactionCommand command, String idempotencyKey) {
        return register(access, command, idempotencyKey, TransactionAssembler.Keep.NOTHING);
    }

    @Override
    public Mono<Transaction> registerScheduled(WorkspaceAccess access, TransactionCommand command, String idempotencyKey) {
        return register(access, command, idempotencyKey, new TransactionAssembler.Keep(null, null, command.categoryId()));
    }

    private Mono<Transaction> register(WorkspaceAccess access, TransactionCommand command, String idempotencyKey,
                                       TransactionAssembler.Keep keep) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId workspaceId = access.workspaceId();
            String key = Idempotency.cleanKey(idempotencyKey);
            Idempotency idempotency = key == null ? null : new Idempotency(key, RequestFingerprint.of(command));
            Mono<Transaction> create = create(access, command, idempotency, keep);
            if (key == null) {
                return create;
            }
            // Con clave: si ya hay un movimiento con ella es un reintento (o un mal uso de la clave); si no, se crea. Si
            // dos peticiones iguales llegan a la vez, el índice único rechaza la segunda y se vuelve a leer la primera.
            return transactions.findByIdempotencyKey(workspaceId, key)
                    .flatMap(existing -> replay(existing, idempotency))
                    .switchIfEmpty(Mono.defer(() -> create.onErrorResume(DuplicateKeyException.class, error ->
                            transactions.findByIdempotencyKey(workspaceId, key)
                                    .flatMap(existing -> replay(existing, idempotency))
                                    .switchIfEmpty(Mono.error(error)))));
        });
    }

    private Mono<Transaction> create(WorkspaceAccess access, TransactionCommand command, Idempotency idempotency,
                                     TransactionAssembler.Keep keep) {
        WorkspaceId workspaceId = access.workspaceId();
        return context.forWorkspace(workspaceId).flatMap(ctx -> assembler.draft(access, command, keep, ctx).flatMap(draft -> {
                    Transaction movement = Transaction.register(draft, workspaceId, access.userId(), clock.instant(),
                            ctx.today(), ctx.base(), idempotency);
                    return txRunner.inTransaction(projectLinks.check(movement).then(Mono.defer(() -> transactions.save(movement)))
                            .flatMap(saved -> changes.created(access, "transaction", saved.id(), saved).thenReturn(saved)));
                }))
                .onErrorMap(DataIntegrityViolationException.class, TransactionConstraints::translate)
                .doOnSuccess(saved -> log.info("Movimiento registrado user={} workspace={} movimiento={} tipo={} estado={}",
                        access.userId().value(), workspaceId.value(), saved.id(), saved.type(), saved.status()))
                // El evento sale después de confirmar la transacción (también la de otro módulo que registre varias cosas
                // a la vez, como pagar una cuota): quien lo escucha ya encuentra el movimiento.
                .flatMap(saved -> saved.isPosted()
                        ? txRunner.afterCommit(() -> TransactionEvents.posted(events, clock, saved)).thenReturn(saved)
                        : Mono.just(saved));
    }

    private Mono<Transaction> replay(Transaction existing, Idempotency incoming) {
        if (existing.idempotency() != null && existing.idempotency().sameRequest(incoming)) {
            log.info("Reintento reconocido por Idempotency-Key workspace={} movimiento={}",
                    existing.workspaceId().value(), existing.id());
            return Mono.just(existing);
        }
        return Mono.error(new ConflictException("IDEMPOTENCY_KEY_REUSED",
                "Esa Idempotency-Key ya se usó con otro cuerpo; usa una clave nueva para un movimiento distinto"));
    }
}
