package com.finanzas.ledger.adapter.in.web.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Lo que pasaría al borrar la cuenta con sus movimientos. */
public record AccountDeletionPreviewResponse(int transactions, List<AffectedAccount> affectedAccounts) {

    public record AffectedAccount(UUID accountId, String name, String currency, BigDecimal change) {
    }
}
