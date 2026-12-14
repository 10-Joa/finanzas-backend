package com.finanzas.identity.domain;

/** Cuándo cuenta una compra con tarjeta en el balance: al pagar la tarjeta (por defecto) o al comprar. */
public enum CardAccountingMode {
    ON_PAYMENT, ON_PURCHASE
}
