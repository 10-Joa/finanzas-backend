package com.finanzas.installments.application.port.in;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * @param actualAmount         lo que cobró el banco por la cuota; null, lo estimado
 * @param paymentTransactionId el pago de la tarjeta que la incluye, o null
 */
public record MarkInstallmentCommand(boolean paid, BigDecimal actualAmount, UUID paymentTransactionId) {
}
