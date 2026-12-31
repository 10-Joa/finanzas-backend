package com.finanzas.ledger.application.port.in;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Pagar una tarjeta desde una cuenta de su misma moneda. {@code amount} baja la deuda principal; {@code extraAmount} baja la de
 * la segunda moneda y {@code extraCost} es lo que costó en la moneda de la tarjeta (van los dos o ninguno). {@code interest}
 * es la parte de {@code amount} que son intereses o comisiones: se anota antes como compra, en {@code interestCategoryId}.
 */
public record CardPaymentCommand(UUID fromAccountId, LocalDate date, BigDecimal amount, BigDecimal extraAmount, BigDecimal extraCost,
                                 BigDecimal interest, UUID interestCategoryId, String interestNote, String note) {
}
