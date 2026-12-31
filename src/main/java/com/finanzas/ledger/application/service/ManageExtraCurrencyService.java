package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.application.port.in.ManageExtraCurrencyUseCase;
import com.finanzas.ledger.application.port.out.AccountRepository;
import com.finanzas.ledger.domain.Account;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class ManageExtraCurrencyService implements ManageExtraCurrencyUseCase {

    private static final Logger log = LoggerFactory.getLogger(ManageExtraCurrencyService.class);

    private final AccountRepository accounts;
    private final CardFinder cards;
    private final TransactionRunner tx;
    private final ChangeLog changes;

    ManageExtraCurrencyService(AccountRepository accounts, CardFinder cards, TransactionRunner tx, ChangeLog changes) {
        this.accounts = accounts;
        this.cards = cards;
        this.tx = tx;
        this.changes = changes;
    }

    @Override
    public Mono<Account> enable(WorkspaceAccess access, UUID cardId, String code, BigDecimal openingBalance) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            Currency currency = AccountInputs.currency(code);
            // Con la tarjeta reservada, dos peticiones a la vez no crean dos
            return tx.inTransaction(cards.requireForUpdate(access.workspaceId(), cardId).flatMap(card -> {
                        if (card.archived()) {
                            return Mono.<Account>error(new ValidationException("accountId", "La cuenta está archivada"));
                        }
                        return accounts.findExtraOf(access.workspaceId(), cardId)
                                .flatMap(extra -> reuse(access, extra, currency, openingBalance))
                                .switchIfEmpty(Mono.defer(() -> create(access, card, currency, openingBalance)));
                    }))
                    .onErrorMap(DuplicateKeyException.class, e -> nameTaken())
                    .doOnSuccess(extra -> log.info("Segunda moneda de tarjeta user={} workspace={} tarjeta={} moneda={}",
                            access.userId().value(), access.workspaceId().value(), cardId, currency.getCurrencyCode()));
        });
    }

    private Mono<Account> create(WorkspaceAccess access, Account card, Currency currency, BigDecimal openingBalance) {
        Account extra = Account.extraCurrency(card, openingBalance == null ? Money.zero(currency) : new Money(openingBalance, currency));
        return accounts.existsLike(extra)
                .flatMap(taken -> taken ? Mono.<Account>error(nameTaken()) : accounts.save(extra))
                .flatMap(saved -> changes.created(access, "account", saved.id(), saved).thenReturn(saved));
    }

    private Mono<Account> reuse(WorkspaceAccess access, Account extra, Currency currency, BigDecimal openingBalance) {
        if (!extra.currency().equals(currency)) {
            return Mono.error(new ValidationException("currency", "Esta tarjeta ya acepta otra moneda"));
        }
        Account active = extra.reactivate();
        Account updated = openingBalance == null ? active : active.withOpeningBalance(new Money(openingBalance, currency));
        return updated.equals(extra) ? Mono.just(extra) : accounts.update(updated)
                .flatMap(saved -> changes.updated(access, "account", extra.id(), extra, saved).thenReturn(saved));
    }

    private static BusinessRuleException nameTaken() {
        return new BusinessRuleException("ACCOUNT_NAME_TAKEN", "Ya existe una cuenta con ese nombre, tipo y moneda");
    }
}
