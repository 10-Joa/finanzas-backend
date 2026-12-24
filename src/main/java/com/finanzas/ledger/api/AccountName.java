package com.finanzas.ledger.api;

import java.util.Currency;
import java.util.UUID;

/**
 * Una cuenta y cómo reconocerla en un archivo. {@code label} es el nombre o, si otra se llama igual, el nombre con su tipo y
 * moneda: «Interbank (Cuenta de ahorro PEN)».
 */
public record AccountName(UUID id, String name, String label, Currency currency, boolean archived) {
}
