package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.application.port.in.TransactionCommand;
import com.finanzas.ledger.application.port.out.AccountRepository;
import com.finanzas.ledger.application.port.out.CategoryRepository;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.domain.Category;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.ledger.domain.TransactionDraft;
import com.finanzas.ledger.domain.TransactionStatus;
import com.finanzas.ledger.domain.TransactionType;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Convierte lo que pidió la persona en un {@link TransactionDraft}: lee el tipo y el estado, carga las cuentas y la
 * categoría DEL ESPACIO (lo de otro espacio «no existe») y resuelve el tipo de cambio. Las reglas del movimiento las
 * comprueba después el dominio ({@link Transaction#register} y {@link Transaction#revise}).
 */
@Component
class TransactionAssembler {

    private static final int IMPLIED_RATE_SCALE = 8;

    private final AccountRepository accounts;
    private final CategoryRepository categories;
    private final ExchangeRateLookup rates;

    TransactionAssembler(AccountRepository accounts, CategoryRepository categories, ExchangeRateLookup rates) {
        this.accounts = accounts;
        this.categories = categories;
        this.rates = rates;
    }

    /** Referencias que se aceptan aunque estén archivadas (null = ninguna): las que lo editado o lo programado ya tenía. */
    record Keep(UUID accountId, UUID toAccountId, UUID categoryId) {

        static final Keep NOTHING = new Keep(null, null, null);

        static Keep of(Transaction current) {
            return new Keep(current.accountId(), current.toAccountId(), current.categoryId());
        }
    }

    /** @param keep lo que se acepta aunque esté archivado; cualquier otra referencia a algo archivado se rechaza */
    Mono<TransactionDraft> draft(WorkspaceAccess access, TransactionCommand c, Keep keep, LedgerContext.Ctx ctx) {
        return Mono.defer(() -> {
            TransactionType type = TransactionType.parse(c.type(), "type");
            TransactionStatus status = TransactionStatus.parseOrDefault(c.status(), "status");
            if (c.date() == null) {
                throw new ValidationException("date", "La fecha es obligatoria");
            }
            if (c.accountId() == null) {
                throw new ValidationException("accountId", "La cuenta es obligatoria");
            }
            WorkspaceId workspaceId = access.workspaceId();
            return loadAccount(workspaceId, c.accountId(), "accountId", keep.accountId()).flatMap(account ->
                    loadOptionalAccount(workspaceId, c.toAccountId(), keep.toAccountId()).flatMap(toAccount ->
                            loadOptionalCategory(workspaceId, c.categoryId(), keep.categoryId()).flatMap(category ->
                                    rateFor(workspaceId, account, ctx.base(), c.exchangeRate(), c.date())
                                            .map(rate -> rate.or(() -> impliedRate(c, toAccount, ctx.base()))).map(rate ->
                                            new TransactionDraft(type, status, c.date(), c.amount(), account,
                                                    toAccount.orElse(null), c.toAmount(), rate.orElse(null),
                                                    category.orElse(null), c.note(), c.projectId(), c.projectItemId())))));
        });
    }

    /** De dónde sale el último tipo de cambio guardado de una moneda a la base. */
    interface RateSource {
        Mono<Optional<BigDecimal>> rate(Currency from, LocalDate date);
    }

    /** Lo mismo con las cuentas y categorías del espacio ya leídas, para comprobar muchos movimientos. No acepta archivadas. */
    Mono<TransactionDraft> draft(TransactionCommand c, Map<UUID, Account> accounts, Map<UUID, Category> categories,
                                 RateSource rateSource, LedgerContext.Ctx ctx) {
        return Mono.defer(() -> {
            TransactionType type = TransactionType.parse(c.type(), "type");
            TransactionStatus status = TransactionStatus.parseOrDefault(c.status(), "status");
            if (c.date() == null) {
                throw new ValidationException("date", "La fecha es obligatoria");
            }
            Account account = usable(accounts.get(c.accountId()), "accountId");
            Optional<Account> toAccount = c.toAccountId() == null ? Optional.empty()
                    : Optional.of(usable(accounts.get(c.toAccountId()), "toAccountId"));
            Category category = c.categoryId() == null ? null : categories.get(c.categoryId());
            if (c.categoryId() != null && (category == null || category.archived())) {
                throw new ValidationException("categoryId", "La categoría no existe en este espacio o está archivada");
            }
            Mono<Optional<BigDecimal>> rate = account.currency().equals(ctx.base()) ? Mono.just(Optional.empty())
                    : c.exchangeRate() != null ? Mono.just(Optional.of(c.exchangeRate()))
                    : rateSource.rate(account.currency(), c.date());
            return rate.map(found -> found.or(() -> impliedRate(c, toAccount, ctx.base())))
                    .map(found -> new TransactionDraft(type, status, c.date(), c.amount(), account, toAccount.orElse(null),
                            c.toAmount(), found.orElse(null), category, c.note(), c.projectId(), c.projectItemId()));
        });
    }

    private static Account usable(Account account, String field) {
        if (account == null || account.archived()) {
            throw new ValidationException(field, "La cuenta no existe en este espacio o está archivada");
        }
        return account;
    }

    /** Ver {@code LedgerFacade.checkReferences}. */
    Mono<Void> checkReferences(WorkspaceId workspaceId, String rawType, UUID accountId, UUID categoryId, UUID keepCategory) {
        return Mono.defer(() -> {
            TransactionType type = TransactionType.parse(rawType, "type");
            if (accountId == null) {
                throw new ValidationException("accountId", "La cuenta es obligatoria");
            }
            if (categoryId == null) {
                throw new ValidationException("categoryId", "La categoría es obligatoria");
            }
            return loadAccount(workspaceId, accountId, "accountId", null)
                    .flatMap(account -> loadOptionalCategory(workspaceId, categoryId, keepCategory))
                    .flatMap(category -> category.orElseThrow().kind() == type.categoryKind()
                            ? Mono.<Void>empty()
                            : Mono.error(new BusinessRuleException("CATEGORY_KIND_MISMATCH",
                            "La categoría no es del tipo del movimiento")));
        });
    }

    private Mono<Account> loadAccount(WorkspaceId workspaceId, UUID id, String field, UUID keep) {
        return accounts.findByIdForShare(workspaceId, id)
                .switchIfEmpty(Mono.error(() -> new ValidationException(field, "La cuenta no existe en este espacio")))
                .flatMap(account -> account.archived() && !account.id().equals(keep)
                        ? Mono.<Account>error(new ValidationException(field, "La cuenta está archivada"))
                        : Mono.just(account));
    }

    private Mono<Optional<Account>> loadOptionalAccount(WorkspaceId workspaceId, UUID id, UUID keep) {
        if (id == null) {
            return Mono.just(Optional.<Account>empty());
        }
        return loadAccount(workspaceId, id, "toAccountId", keep).map(Optional::of);
    }

    private Mono<Optional<Category>> loadOptionalCategory(WorkspaceId workspaceId, UUID id, UUID keep) {
        if (id == null) {
            return Mono.just(Optional.<Category>empty());
        }
        return categories.findById(workspaceId, id)
                .switchIfEmpty(Mono.error(() -> new ValidationException("categoryId", "La categoría no existe en este espacio")))
                .flatMap(category -> category.archived() && !category.id().equals(keep)
                        ? Mono.<Category>error(new ValidationException("categoryId", "La categoría está archivada"))
                        : Mono.just(category))
                .map(Optional::of);
    }

    /** Una transferencia de otra moneda a la base ya dice su tipo de cambio: lo que entra ÷ lo que sale. */
    private static Optional<BigDecimal> impliedRate(TransactionCommand c, Optional<Account> toAccount, Currency base) {
        boolean known = toAccount.isPresent() && toAccount.get().currency().equals(base)
                && c.amount() != null && c.amount().signum() > 0 && c.toAmount() != null && c.toAmount().signum() > 0;
        return known ? Optional.of(c.toAmount().divide(c.amount(), IMPLIED_RATE_SCALE, RoundingMode.HALF_UP)) : Optional.empty();
    }

    /**
     * Cuenta en la moneda base: sin tipo de cambio. Otra moneda: el indicado por la persona o, si no, el último guardado
     * (directo o invertido) con fecha igual o anterior al movimiento. Si no hay ninguno, queda vacío y el dominio
     * responde EXCHANGE_RATE_REQUIRED.
     */
    private Mono<Optional<BigDecimal>> rateFor(WorkspaceId workspaceId, Account account, Currency base, BigDecimal provided,
                                               LocalDate date) {
        if (account.currency().equals(base)) {
            return Mono.just(Optional.<BigDecimal>empty());
        }
        if (provided != null) {
            return Mono.just(Optional.of(provided));
        }
        return rates.rate(workspaceId, account.currency(), base, date);
    }
}
