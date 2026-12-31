package com.finanzas.ledger.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Lo que pasó un día en una tarjeta. {@code spent} y {@code paid} están en su moneda; {@code extraSpent} y {@code extraPaid},
 * en la segunda. Lo que se pagó de la segunda deuda con dinero de la moneda de la tarjeta va en {@code paid}: es lo que costó.
 */
public record CardDay(LocalDate date, BigDecimal spent, BigDecimal extraSpent, BigDecimal paid, BigDecimal extraPaid) {
}
