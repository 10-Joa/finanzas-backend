package com.finanzas.ledger.application.port.in;

import com.finanzas.shared.domain.Money;
import java.util.List;
import java.util.UUID;

/** Lo que pasaría al borrar una cuenta con sus movimientos: cuántos se borran y qué otras cuentas cambian de saldo. */
public record AccountDeletionPreview(int transactions, List<AffectedAccount> affectedAccounts) {

    /** {@code change}: cuánto sube (positivo) o baja (negativo) su saldo al borrar sus transferencias con la cuenta. */
    public record AffectedAccount(UUID accountId, String name, Money change) {
    }
}
