package com.finanzas.ledger.application.port.in;

import com.finanzas.ledger.domain.Transaction;

/** Lo registrado al pagar una tarjeta. {@code extraPayment} es el pago de la segunda moneda, o null si no se pagó. */
public record CardPayment(Transaction payment, Transaction extraPayment) {
}
