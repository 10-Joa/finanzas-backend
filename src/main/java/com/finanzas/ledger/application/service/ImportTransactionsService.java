package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.TransactionImporter;
import com.finanzas.ledger.application.port.out.AccountRepository;
import com.finanzas.ledger.application.port.out.CategoryRepository;
import com.finanzas.ledger.application.port.out.TransactionRepository;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.domain.Category;
import com.finanzas.ledger.domain.MovementKey;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.application.DomainEventPublisher;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.DomainException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class ImportTransactionsService implements TransactionImporter {

    private static final Logger log = LoggerFactory.getLogger(ImportTransactionsService.class);

    private final LedgerContext context;
    private final TransactionAssembler assembler;
    private final AccountRepository accounts;
    private final CategoryRepository categories;
    private final ExchangeRateLookup rates;
    private final TransactionRepository transactions;
    private final TransactionRunner tx;
    private final DomainEventPublisher events;
    private final Clock clock;

    ImportTransactionsService(LedgerContext context, TransactionAssembler assembler, AccountRepository accounts,
                              CategoryRepository categories, ExchangeRateLookup rates, TransactionRepository transactions,
                              TransactionRunner tx, DomainEventPublisher events, Clock clock) {
        this.context = context;
        this.assembler = assembler;
        this.accounts = accounts;
        this.categories = categories;
        this.rates = rates;
        this.transactions = transactions;
        this.tx = tx;
        this.events = events;
        this.clock = clock;
    }

    @Override
    public Mono<List<Check>> check(WorkspaceAccess access, List<NewTransaction> movements) {
        return build(access, movements).flatMap(built -> {
            List<LocalDate> dates = built.stream().filter(b -> b.movement() != null).map(b -> b.movement().date()).sorted().toList();
            Mono<Set<MovementKey>> existing = dates.isEmpty() ? Mono.just(Set.of())
                    : transactions.findKeys(access.workspaceId(), dates.getFirst(), dates.getLast()).collect(Collectors.toSet());
            return existing.map(keys -> built.stream()
                    .map(b -> new Check(b.error() == null ? null : b.error().getMessage(),
                            b.movement() != null && keys.contains(MovementKey.of(b.movement()))))
                    .toList());
        });
    }

    @Override
    public Mono<List<UUID>> register(WorkspaceAccess access, List<NewTransaction> movements) {
        return lockAccounts(access.workspaceId(), movements).then(Mono.defer(() -> build(access, movements)))
                .flatMapIterable(built -> built)
                .concatMap(b -> b.error() != null ? Mono.<Transaction>error(b.error()) : transactions.save(b.movement()))
                .collectList()
                .flatMap(saved -> tx.afterCommit(() -> saved.stream().filter(Transaction::isPosted)
                                .forEach(t -> TransactionEvents.posted(events, clock, t)))
                        .thenReturn(saved.stream().map(Transaction::id).toList()))
                .doOnSuccess(ids -> log.info("Movimientos importados user={} workspace={} cantidad={}",
                        access.userId().value(), access.workspaceId().value(), ids.size()));
    }

    /**
     * Un movimiento importado nunca es el pago de una cuota ni el aporte de una meta (esos los crean sus módulos), así que
     * no hay que avisarle a nadie.
     */
    @Override
    public Mono<Void> delete(WorkspaceAccess access, List<UUID> transactionIds) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return transactionIds.isEmpty() ? Mono.empty()
                    : transactions.markAllDeleted(access.workspaceId(), transactionIds, clock.instant());
        });
    }

    /** Hasta terminar, nadie borra ni cambia de moneda las cuentas que se usan. Siempre en el mismo orden. */
    private Mono<Void> lockAccounts(WorkspaceId ws, List<NewTransaction> movements) {
        return Flux.fromStream(() -> movements.stream().flatMap(m -> Stream.of(m.accountId(), m.toAccountId()))
                .filter(Objects::nonNull).distinct().sorted()).concatMap(id -> accounts.findByIdForShare(ws, id)).then();
    }

    /** Un movimiento listo para guardar, o el error de negocio que lo impide. */
    private record Built(Transaction movement, DomainException error) {
    }

    private Mono<List<Built>> build(WorkspaceAccess access, List<NewTransaction> movements) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId ws = access.workspaceId();
            return context.forWorkspace(ws).flatMap(ctx -> accounts.findAll(ws, true).collectMap(Account::id)
                    .flatMap(accountsById -> categories.findAll(ws, null).collectMap(Category::id).flatMap(categoriesById -> {
                        Map<String, Mono<Optional<BigDecimal>>> known = new HashMap<>();
                        TransactionAssembler.RateSource rateSource = (from, date) -> known.computeIfAbsent(
                                from.getCurrencyCode() + date, key -> rates.rate(ws, from, ctx.base(), date).cache());
                        return Flux.fromIterable(movements)
                                .concatMap(m -> assembler.draft(LedgerFacadeService.toCommand(m), accountsById, categoriesById, rateSource, ctx)
                                        .map(draft -> new Built(Transaction.register(draft, ws, access.userId(), clock.instant(),
                                                ctx.today(), ctx.base(), null), null))
                                        .onErrorResume(DomainException.class, error -> Mono.just(new Built(null, error))))
                                .collectList();
                    })));
        });
    }
}
