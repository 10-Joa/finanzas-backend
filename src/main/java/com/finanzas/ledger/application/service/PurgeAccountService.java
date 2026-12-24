package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.application.port.in.AccountDeletionPreview;
import com.finanzas.ledger.application.port.in.AccountDeletionPreview.AffectedAccount;
import com.finanzas.ledger.application.port.in.PurgeAccountUseCase;
import com.finanzas.ledger.application.port.out.AccountRepository;
import com.finanzas.ledger.application.port.out.TransactionRepository;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class PurgeAccountService implements PurgeAccountUseCase {

    private static final Logger log = LoggerFactory.getLogger(PurgeAccountService.class);

    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final TransactionRemover remover;
    private final AccountUsageGuard usage;
    private final TransactionRunner tx;
    private final Clock clock;
    private final ChangeLog changes;

    PurgeAccountService(AccountRepository accounts, TransactionRepository transactions, TransactionRemover remover,
                        AccountUsageGuard usage, TransactionRunner tx, Clock clock, ChangeLog changes) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.remover = remover;
        this.usage = usage;
        this.tx = tx;
        this.clock = clock;
        this.changes = changes;
    }

    @Override
    public Mono<AccountDeletionPreview> preview(WorkspaceAccess access, UUID accountId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId ws = access.workspaceId();
            return accounts.findById(ws, accountId)
                    .switchIfEmpty(Mono.error(() -> new NotFoundException("La cuenta")))
                    .then(Mono.defer(() -> Mono.zip(accounts.findAll(ws, true).collectList(),
                            transactions.findAllOfAccount(ws, accountId).collectList())))
                    .map(found -> new AccountDeletionPreview(found.getT2().size(),
                            affected(accountId, found.getT1(), found.getT2())));
        });
    }

    /** Una transferencia pendiente no está en ningún saldo: borrarla no cambia el de la otra cuenta. */
    private static List<AffectedAccount> affected(UUID accountId, List<Account> all, List<Transaction> movements) {
        Map<UUID, BigDecimal> change = new HashMap<>();
        for (Transaction t : movements) {
            if (t.toAccountId() == null || !t.isPosted()) {
                continue;
            }
            if (t.accountId().equals(accountId)) {
                Money received = t.toAmount() == null ? t.amount() : t.toAmount();
                change.merge(t.toAccountId(), received.amount().negate(), BigDecimal::add);
            } else {
                change.merge(t.accountId(), t.amount().amount(), BigDecimal::add);
            }
        }
        return all.stream().filter(a -> !a.id().equals(accountId))
                .filter(a -> change.getOrDefault(a.id(), BigDecimal.ZERO).signum() != 0)
                .map(a -> new AffectedAccount(a.id(), a.name(), new Money(change.get(a.id()), a.currency())))
                .toList();
    }

    @Override
    public Mono<Void> purge(WorkspaceAccess access, UUID accountId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.OWNER);
            WorkspaceId ws = access.workspaceId();
            // Con la cuenta reservada nadie registra en ella mientras se borra
            return tx.inTransaction(accounts.findByIdForUpdate(ws, accountId)
                            .switchIfEmpty(Mono.error(() -> new NotFoundException("La cuenta")))
                            .flatMap(account -> requireUnused(ws, accountId)
                                    .then(Mono.defer(() -> transactions.findAllOfAccount(ws, accountId).map(Transaction::id).collectList()))
                                    .flatMapIterable(ids -> ids)
                                    .concatMap(id -> remover.remove(access, id))
                                    // Borrar el pago de una cuota reabre su plan: si era de esta tarjeta, no se puede borrar
                                    .then(Mono.defer(() -> requireUnused(ws, accountId)))
                                    .then(Mono.defer(() -> accounts.markDeleted(ws, accountId, clock.instant())))
                                    .then(Mono.defer(() -> changes.deleted(access, "account", accountId, account)))))
                    .doOnSuccess(done -> log.info("Cuenta borrada con sus movimientos user={} workspace={} cuenta={}",
                            access.userId().value(), ws.value(), accountId));
        });
    }

    private Mono<Void> requireUnused(WorkspaceId ws, UUID accountId) {
        return usage.isInUse(ws, accountId).flatMap(inUse -> inUse
                ? Mono.<Void>error(new ConflictException("ACCOUNT_IN_USE",
                "La cuenta se usa en reglas recurrentes, planes de cuotas o metas activos"))
                : Mono.<Void>empty());
    }
}
