package com.finanzas.ledger.application.service;

import com.finanzas.ledger.application.port.out.AccountRepository;
import com.finanzas.ledger.domain.Account;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Busca una tarjeta por la cuenta principal: la de su segunda moneda no tiene estados de cuenta ni periodos propios. */
@Component
class CardFinder {

    private final AccountRepository accounts;

    CardFinder(AccountRepository accounts) {
        this.accounts = accounts;
    }

    Mono<Account> require(WorkspaceId workspaceId, UUID accountId) {
        return check(accounts.findById(workspaceId, accountId));
    }

    Mono<Account> requireForUpdate(WorkspaceId workspaceId, UUID accountId) {
        return check(accounts.findByIdForUpdate(workspaceId, accountId));
    }

    private static Mono<Account> check(Mono<Account> found) {
        return found.switchIfEmpty(Mono.error(() -> new NotFoundException("La cuenta")))
                .flatMap(account -> account.isCreditCard() && account.mainCardId() == null
                        ? Mono.just(account)
                        : Mono.<Account>error(new BusinessRuleException("NOT_A_CREDIT_CARD",
                        "Solo las tarjetas de crédito tienen estados de cuenta")));
    }
}
