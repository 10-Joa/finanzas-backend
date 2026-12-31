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
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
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
                    .flatMap(this::withExtra)
                    .flatMap(own -> Mono.zip(accounts.findAll(ws, true).collectList(), movements(ws, own).collectList())
                            .map(found -> new AccountDeletionPreview(found.getT2().size(), affected(own, found.getT1(), found.getT2()))));
        });
    }

    /** Una transferencia pendiente no está en ningún saldo: borrarla no cambia el de la otra cuenta. */
    private static List<AffectedAccount> affected(List<Account> own, List<Account> all, List<Transaction> movements) {
        Set<UUID> gone = own.stream().map(Account::id).collect(Collectors.toSet());
        Map<UUID, BigDecimal> change = new HashMap<>();
        for (Transaction t : movements) {
            if (t.toAccountId() == null || !t.isPosted()) {
                continue;
            }
            if (gone.contains(t.accountId())) {
                Money received = t.toAmount() == null ? t.amount() : t.toAmount();
                change.merge(t.toAccountId(), received.amount().negate(), BigDecimal::add);
            } else {
                change.merge(t.accountId(), t.amount().amount(), BigDecimal::add);
            }
        }
        return all.stream().filter(a -> !gone.contains(a.id()))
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
                            .flatMap(this::withExtra)
                            .flatMap(own -> requireUnused(ws, own)
                                    .then(Mono.defer(() -> movements(ws, own).map(Transaction::id).collectList()))
                                    .flatMapIterable(ids -> ids)
                                    .concatMap(id -> remover.remove(access, id))
                                    // Borrar el pago de una cuota reabre su plan: si era de esta tarjeta, no se puede borrar
                                    .then(Mono.defer(() -> requireUnused(ws, own)))
                                    .thenMany(Flux.fromIterable(own))
                                    .concatMap(account -> accounts.markDeleted(ws, account.id(), clock.instant())
                                            .then(Mono.defer(() -> changes.deleted(access, "account", account.id(), account))))
                                    .then()))
                    .doOnSuccess(done -> log.info("Cuenta borrada con sus movimientos user={} workspace={} cuenta={}",
                            access.userId().value(), ws.value(), accountId));
        });
    }

    /** Una tarjeta se borra con su segunda moneda, que va primero. */
    private Mono<List<Account>> withExtra(Account account) {
        return accounts.findExtraOf(account.workspaceId(), account.id()).map(extra -> List.of(extra, account))
                .defaultIfEmpty(List.of(account));
    }

    /** Uno entre las dos monedas de la tarjeta sale una sola vez. */
    private Flux<Transaction> movements(WorkspaceId ws, List<Account> own) {
        return Flux.fromIterable(own).concatMap(account -> transactions.findAllOfAccount(ws, account.id())).distinct(Transaction::id);
    }

    private Mono<Void> requireUnused(WorkspaceId ws, List<Account> own) {
        return Flux.fromIterable(own).concatMap(account -> usage.isInUse(ws, account.id())).any(used -> used).flatMap(inUse -> inUse
                ? Mono.<Void>error(new ConflictException("ACCOUNT_IN_USE",
                "La cuenta se usa en reglas recurrentes, planes de cuotas o metas activos"))
                : Mono.<Void>empty());
    }
}
