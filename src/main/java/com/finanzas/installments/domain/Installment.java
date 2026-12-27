package com.finanzas.installments.domain;

import com.finanzas.shared.domain.Money;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Una cuota. {@code principal} es la parte de capital del monto estimado (iguales si no hay interés). {@code actual} solo
 * existe si está pagada. {@code paymentTransactionId} es el pago: el suyo propio ({@code paidSeparately}) o el de la tarjeta
 * entera, que puede cubrir varias; falta si solo se marcó. {@code interestTransactionId}: el interés cargado a la tarjeta.
 */
public record Installment(int number, LocalDate dueDate, Money estimated, Money principal, Money actual,
                          InstallmentStatus status, UUID paymentTransactionId, UUID interestTransactionId,
                          boolean paidSeparately) {

    static Installment pending(int number, LocalDate dueDate, Money estimated, Money principal) {
        return new Installment(number, dueDate, estimated, principal, null, InstallmentStatus.PENDING, null, null, false);
    }

    public boolean isPaid() {
        return status == InstallmentStatus.PAID;
    }

    public boolean isPending() {
        return status == InstallmentStatus.PENDING;
    }

    /** Qué parte de lo pagado reduce la deuda de la tarjeta: hasta el capital de la cuota. Lo demás es interés. */
    public Money toCard(Money paid) {
        return paid.amount().compareTo(principal.amount()) > 0 ? principal : paid;
    }

    Installment paid(Money actualAmount, UUID transactionId) {
        return new Installment(number, dueDate, estimated, principal, actualAmount, InstallmentStatus.PAID, transactionId, null, true);
    }

    Installment marked(Money actualAmount, UUID cardPaymentId, UUID interestId) {
        return new Installment(number, dueDate, estimated, principal, actualAmount, InstallmentStatus.PAID, cardPaymentId, interestId, false);
    }

    public Installment reopened() {
        return pending(number, dueDate, estimated, principal);
    }
}
