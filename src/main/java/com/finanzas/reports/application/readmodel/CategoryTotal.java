package com.finanzas.reports.application.readmodel;

import java.math.BigDecimal;
import java.util.UUID;

/** Gasto de una categoría en la moneda base. Sin categoría ({@code categoryId} y {@code name} null) es el pago de tarjetas. */
public record CategoryTotal(UUID categoryId, String name, BigDecimal amount) {
}
