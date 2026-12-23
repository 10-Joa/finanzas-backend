package com.finanzas.reports.application.readmodel;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Un movimiento con los nombres ya resueltos. {@code toAccount} solo viene en las transferencias. */
public record ExportedTransaction(LocalDate date, String type, String status, String account, String category, BigDecimal amount,
                                  String currency, BigDecimal exchangeRate, BigDecimal amountBase, String note, String project,
                                  String toAccount) {
}
