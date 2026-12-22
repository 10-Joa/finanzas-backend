package com.finanzas.ledger.application.port.in;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Un tipo de cambio manual: {@code rate} son unidades de {@code toCurrency} por 1 de {@code fromCurrency}. */
public record ExchangeRateCommand(String fromCurrency, String toCurrency, LocalDate date, BigDecimal rate) {
}
