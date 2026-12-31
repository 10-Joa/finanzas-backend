package com.finanzas.ledger.domain;

import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Objects;
import java.util.UUID;

/**
 * Estado de cuenta de una tarjeta en un mes: las fechas REALES de corte y pago, que cambian mes a mes. Si un mes no
 * tiene estado, se usan el día de corte y de pago de la cuenta. {@code paidAt} lo marca el pago de la tarjeta (paso 8).
 * {@code extraAmount} es la parte en la segunda moneda de la tarjeta, y {@code totalAmount} lo que cobra el banco por todo, en
 * la moneda de la tarjeta.
 */
public record CardStatement(UUID accountId, StatementPeriod period, LocalDate closingDate, LocalDate dueDate,
                            Money statementAmount, Money minimumPayment, Instant paidAt,
                            BigDecimal extraAmount, Money totalAmount) {

    public CardStatement {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(period, "period");
        if (closingDate == null) {
            throw new ValidationException("closingDate", "La fecha de corte es obligatoria");
        }
        if (dueDate == null) {
            throw new ValidationException("dueDate", "La fecha de pago es obligatoria");
        }
        if (dueDate.isBefore(closingDate)) {
            throw new ValidationException("dueDate", "La fecha de pago no puede ser anterior a la fecha de corte");
        }
        requireAmount(statementAmount, "statementAmount");
        requireAmount(minimumPayment, "minimumPayment");
        requireAmount(totalAmount, "totalAmount");
        if (extraAmount != null && extraAmount.signum() < 0) {
            throw new ValidationException("extraAmount", "El monto no puede ser negativo");
        }
    }

    /** Arma el estado de una tarjeta; los montos son opcionales y están en la moneda de la tarjeta. */
    public static CardStatement of(Account card, StatementPeriod period, LocalDate closingDate, LocalDate dueDate,
                                   BigDecimal statementAmount, BigDecimal minimumPayment, Instant paidAt) {
        if (!card.isCreditCard()) {
            throw new BusinessRuleException("NOT_A_CREDIT_CARD", "Solo las tarjetas de crédito tienen estados de cuenta");
        }
        return new CardStatement(card.id(), period, closingDate, dueDate,
                statementAmount == null ? null : new Money(statementAmount, card.currency()),
                minimumPayment == null ? null : new Money(minimumPayment, card.currency()), paidAt, null, null);
    }

    /** Lo mismo con la parte en la segunda moneda y el total; los dos son opcionales. */
    public CardStatement withExtra(BigDecimal newExtraAmount, BigDecimal newTotalAmount, Currency currency) {
        return new CardStatement(accountId, period, closingDate, dueDate, statementAmount, minimumPayment, paidAt, newExtraAmount,
                newTotalAmount == null ? null : new Money(newTotalAmount, currency));
    }

    private static void requireAmount(Money money, String field) {
        if (money == null) {
            return;
        }
        if (money.isNegative()) {
            throw new ValidationException(field, "El monto no puede ser negativo");
        }
        if (money.amount().compareTo(Account.MAX_AMOUNT) > 0) {
            throw new ValidationException(field, "El monto es demasiado grande");
        }
    }
}
