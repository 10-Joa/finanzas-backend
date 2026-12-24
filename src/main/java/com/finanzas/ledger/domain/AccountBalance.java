package com.finanzas.ledger.domain;

import com.finanzas.shared.domain.Money;
import java.util.Objects;
import java.util.UUID;

/**
 * Saldo actual de una cuenta: saldo inicial + ingresos − egresos ± transferencias, solo movimientos POSTED y no borrados.
 * En una tarjeta el saldo es negativo cuando hay deuda.
 */
public record AccountBalance(UUID accountId, String name, AccountType type, UUID customTypeId, Money balance) {

    public AccountBalance {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(balance, "balance");
    }

    /** La deuda de una tarjeta en positivo (cero si no debe nada); null si no es una tarjeta. */
    public Money debt() {
        if (!type.isCreditCard()) {
            return null;
        }
        return balance.isNegative() ? balance.negate() : Money.zero(balance.currency());
    }
}
