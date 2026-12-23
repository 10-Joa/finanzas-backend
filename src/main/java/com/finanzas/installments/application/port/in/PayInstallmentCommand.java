package com.finanzas.installments.application.port.in;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * {@code actualAmount} va en la moneda de la tarjeta. {@code exchangeRate} (unidades de la moneda de la cuenta de origen
 * por 1 de la tarjeta) solo se usa si las monedas difieren; si no llega, se toma el último guardado. Sin fecha, hoy.
 */
public record PayInstallmentCommand(UUID fromAccountId, BigDecimal actualAmount, LocalDate date, String note,
                                    BigDecimal exchangeRate) {
}
