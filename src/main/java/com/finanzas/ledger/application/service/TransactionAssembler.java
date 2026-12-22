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
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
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

    private final AccountRepository accounts;
    private final CategoryRepository categories;
    private final ExchangeRateLookup rates;

    TransactionAssembler(AccountRepository accounts, CategoryRepository categories, ExchangeRateLookup rates) {
        this.accounts = accounts;
        this.categories = categories;
        this.rates = rates;
    }

    /**
     * @param current el movimiento que se edita (null al registrar): sus cuentas y categoría actuales se aceptan aunque
     *                hayan sido archivadas después; una referencia NUEVA a algo archivado se rechaza
     */
    Mono<TransactionDraft> draft(WorkspaceAccess access, TransactionCommand c, Transaction current, LedgerContext.Ctx ctx) {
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
            UUID keepAccount = current == null ? null : current.accountId();
            UUID keepToAccount = current == null ? null : current.toAccountId();
            UUID keepCategory = current == null ? null : current.categoryId();
            return loadAccount(workspaceId, c.accountId(), "accountId", keepAccount).flatMap(account ->
                    loadOptionalAccount(workspaceId, c.toAccountId(), keepToAccount).flatMap(toAccount ->
                            loadOptionalCategory(workspaceId, c.categoryId(), keepCategory).flatMap(category ->
                                    rateFor(workspaceId, account, ctx.base(), c.exchangeRate(), c.date()).map(rate ->
                                            new TransactionDraft(type, status, c.date(), c.amount(), account,
                                                    toAccount.orElse(null), c.toAmount(), rate.orElse(null),
                                                    category.orElse(null), c.note(), c.projectId(), c.projectItemId())))));
        });
    }

    private Mono<Account> loadAccount(WorkspaceId workspaceId, UUID id, String field, UUID keep) {
        return accounts.findById(workspaceId, id)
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
