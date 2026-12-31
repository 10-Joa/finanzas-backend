package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.api.AccountInfo;
import com.finanzas.ledger.api.LedgerFacade;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.ledger.api.ScheduledData;
import com.finanzas.ledger.application.port.in.CategoryCommand;
import com.finanzas.ledger.application.port.in.ListCategoriesQuery;
import com.finanzas.ledger.application.port.in.ManageCategoriesUseCase;
import com.finanzas.ledger.application.port.in.RegisterTransactionUseCase;
import com.finanzas.ledger.application.port.in.TransactionCommand;
import com.finanzas.ledger.application.port.out.AccountRepository;
import com.finanzas.ledger.application.port.out.TransactionRepository;
import com.finanzas.ledger.domain.Category;
import com.finanzas.ledger.domain.Idempotency;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.ledger.domain.TransactionFilter;
import com.finanzas.ledger.domain.TransactionStatus;
import com.finanzas.ledger.domain.TransactionType;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.RequestLanguage;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** La puerta por la que otros módulos registran dinero: usa exactamente el mismo caso de uso que {@code POST /transactions}. */
@Service
class LedgerFacadeService implements LedgerFacade {

    private final RegisterTransactionUseCase register;
    private final TransactionAssembler assembler;
    private final AccountRepository accounts;
    private final ExchangeRateLookup rates;
    private final ListCategoriesQuery listCategories;
    private final ManageCategoriesUseCase manageCategories;
    private final TransactionRepository transactions;
    private final PendingFollower pending;
    private final Clock clock;
    private final ChangeLog changes;

    LedgerFacadeService(RegisterTransactionUseCase register, TransactionAssembler assembler, AccountRepository accounts,
                        ExchangeRateLookup rates, ListCategoriesQuery listCategories,
                        ManageCategoriesUseCase manageCategories, TransactionRepository transactions, PendingFollower pending,
                        Clock clock, ChangeLog changes) {
        this.register = register;
        this.assembler = assembler;
        this.accounts = accounts;
        this.rates = rates;
        this.listCategories = listCategories;
        this.manageCategories = manageCategories;
        this.transactions = transactions;
        this.pending = pending;
        this.clock = clock;
        this.changes = changes;
    }

    @Override
    public Mono<RegisteredTransaction> registerTransaction(WorkspaceAccess access, NewTransaction t, String idempotencyKey) {
        return register.register(access, toCommand(t), idempotencyKey).map(LedgerFacadeService::toRegistered);
    }

    @Override
    public Mono<RegisteredTransaction> registerScheduled(WorkspaceAccess access, NewTransaction t, String idempotencyKey) {
        return register.registerScheduled(access, toCommand(t), idempotencyKey).map(LedgerFacadeService::toRegistered);
    }

    @Override
    public Mono<Void> updateScheduled(WorkspaceAccess access, String keyPrefix, ScheduledData before, ScheduledData after) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return pending.follow(access, keyPrefix, before, after);
        });
    }

    @Override
    public Mono<Void> checkReferences(WorkspaceAccess access, String type, UUID accountId, UUID categoryId, UUID currentCategoryId) {
        return assembler.checkReferences(access.workspaceId(), type, accountId, categoryId, currentCategoryId);
    }

    @Override
    public Mono<AccountInfo> findAccount(WorkspaceAccess access, UUID accountId) {
        return accounts.findByIdForShare(access.workspaceId(), accountId)
                .map(a -> new AccountInfo(a.id(), a.currency(), a.isCreditCard(), a.archived()));
    }

    @Override
    public Mono<BigDecimal> findExchangeRate(WorkspaceAccess access, Currency from, Currency to, LocalDate date) {
        return rates.rate(access.workspaceId(), from, to, date).flatMap(Mono::justOrEmpty);
    }

    @Override
    public Mono<UUID> expenseCategoryNamed(WorkspaceAccess access, String spanish, String english) {
        return RequestLanguage.current().flatMap(language -> {
            String wanted = language.pick(spanish, english);
            return listCategories.list(access, "EXPENSE").filter(Category::isRoot).collectList()
                    // Si están las dos, la de su idioma
                    .flatMap(all -> Mono.justOrEmpty(named(all, wanted).or(() -> named(all, language.pick(english, spanish)))))
                    .switchIfEmpty(Mono.defer(() -> manageCategories.create(access, new CategoryCommand(wanted, "EXPENSE", null))))
                    .map(Category::id);
        });
    }

    private static Optional<Category> named(List<Category> all, String name) {
        return all.stream().filter(c -> Category.nameKey(c.name()).equals(Category.nameKey(name))).findFirst();
    }

    @Override
    public Mono<Void> deleteByIdempotencyKey(WorkspaceAccess access, String idempotencyKey) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return transactions.findByIdempotencyKey(access.workspaceId(), idempotencyKey)
                    .flatMap(found -> deleteTransaction(access, found.id()));
        });
    }

    @Override
    public Mono<Void> deleteTransaction(WorkspaceAccess access, UUID transactionId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return transactions.findByIdForUpdate(access.workspaceId(), transactionId)   // vacío si ya se borró
                    .flatMap(t -> transactions.markDeleted(access.workspaceId(), t.id(), clock.instant())
                            .then(Mono.defer(() -> changes.deleted(access, "transaction", t.id(), t))));
        });
    }

    @Override
    public Mono<RegisteredTransaction> findTransaction(WorkspaceAccess access, UUID transactionId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return transactions.findByIdForUpdate(access.workspaceId(), transactionId).map(LedgerFacadeService::toRegistered);
        });
    }

    @Override
    public Mono<RegisteredTransaction> findByIdempotencyKey(WorkspaceAccess access, String idempotencyKey) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            String key = Idempotency.cleanKey(idempotencyKey);
            return key == null ? Mono.empty()
                    : transactions.findByIdempotencyKey(access.workspaceId(), key).map(LedgerFacadeService::toRegistered);
        });
    }

    @Override
    public Flux<RegisteredTransaction> plannedExpensesOfProject(WorkspaceAccess access, UUID projectId) {
        return Flux.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return transactions.findPage(access.workspaceId(), new TransactionFilter(null, null, null, null, null, projectId,
                            TransactionType.EXPENSE, TransactionStatus.PLANNED), null, Integer.MAX_VALUE)
                    .sort(Comparator.comparing(Transaction::date).thenComparing(Transaction::createdAt).thenComparing(Transaction::id))
                    .map(LedgerFacadeService::toRegistered);
        });
    }

    static TransactionCommand toCommand(NewTransaction t) {
        return new TransactionCommand(t.type(), t.date(), t.amount(), t.accountId(), t.status(), t.toAccountId(),
                t.toAmount(), t.exchangeRate(), t.categoryId(), t.note(), t.projectId(), t.projectItemId());
    }

    static RegisteredTransaction toRegistered(Transaction t) {
        return new RegisteredTransaction(t.id(), t.type().name(), t.status().name(), t.date(), t.amount().amount(),
                t.amount().currency().getCurrencyCode(), t.exchangeRate(), t.amountBase(), t.accountId(), t.toAccountId(),
                t.toAmount() == null ? null : t.toAmount().amount(), t.categoryId(), t.note(), t.projectId(),
                t.projectItemId(), t.createdBy().value(), t.createdAt(), t.version());
    }
}
