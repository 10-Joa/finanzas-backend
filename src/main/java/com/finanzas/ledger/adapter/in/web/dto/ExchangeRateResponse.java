package com.finanzas.ledger.adapter.in.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record ExchangeRateResponse(UUID id, String fromCurrency, String toCurrency, LocalDate date, BigDecimal rate,
                                   String source) {
}
