package com.finanzas.ledger.api;

import java.util.Currency;
import java.util.UUID;

/** Una cuenta y su nombre, para reconocerla en un archivo. */
public record AccountName(UUID id, String name, Currency currency, boolean archived) {
}
