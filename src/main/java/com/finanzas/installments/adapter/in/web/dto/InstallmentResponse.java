package com.finanzas.installments.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.finanzas.installments.domain.Installment;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * {@code actualAmount} y {@code paidSeparately} solo vienen en una cuota pagada; {@code paymentTransactionId}, si además se sabe
 * con qué movimiento se pagó.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record InstallmentResponse(int number, LocalDate dueDate, BigDecimal estimatedAmount, BigDecimal actualAmount,
                                  String status, UUID paymentTransactionId, Boolean paidSeparately) {

    public static InstallmentResponse of(Installment i) {
        return new InstallmentResponse(i.number(), i.dueDate(), i.estimated().amount(),
                i.actual() == null ? null : i.actual().amount(), i.status().name(), i.paymentTransactionId(),
                i.isPaid() ? i.paidSeparately() : null);
    }
}
