package com.finanzas.ledger.api;

import java.util.Currency;
import java.util.UUID;

/** Lo que otro módulo puede saber de una cuenta antes de usarla. */
public record AccountInfo(UUID id, Currency currency, boolean creditCard, boolean archived) {
}
