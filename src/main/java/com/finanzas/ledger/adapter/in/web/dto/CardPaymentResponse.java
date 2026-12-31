package com.finanzas.ledger.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Lo registrado al pagar una tarjeta. {@code extraPayment} no va si no se pagó la segunda moneda. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CardPaymentResponse(TransactionResponse payment, TransactionResponse extraPayment) {
}
