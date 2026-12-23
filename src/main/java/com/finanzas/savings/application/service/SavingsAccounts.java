package com.finanzas.savings.application.service;

import com.finanzas.ledger.api.AccountInfo;
import com.finanzas.savings.domain.SavingsGoal;
import com.finanzas.shared.domain.ValidationException;
import reactor.core.publisher.Mono;

/** Dónde puede estar guardado el dinero de una meta: en una cuenta propia de su misma moneda, nunca en una tarjeta. */
final class SavingsAccounts {

    private SavingsAccounts() {
    }

    static Mono<Void> check(AccountInfo account, SavingsGoal goal, String field) {
        if (account.creditCard()) {
            return Mono.error(new ValidationException(field, "El ahorro no puede estar en una tarjeta de crédito"));
        }
        if (!account.currency().equals(goal.currency())) {
            return Mono.error(new ValidationException(field, "La cuenta de ahorro debe estar en la moneda de la meta ("
                    + goal.currency().getCurrencyCode() + ")"));
        }
        return Mono.empty();
    }
}
