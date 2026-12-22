package com.finanzas.ledger.application.port.in;

import com.finanzas.ledger.domain.AccountBalance;
import com.finanzas.shared.domain.Money;

/** El saldo de una cuenta y su equivalente en la moneda base del espacio ({@code balanceBase} es null si no hay tipo de cambio). */
public record AccountBalanceView(AccountBalance balance, Money balanceBase) {
}
