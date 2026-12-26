package com.finanzas.savings.domain;

import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/** Aporte (positivo) o retiro (negativo) de una meta. {@code transactionId} null = solo seguimiento, sin mover saldos. */
public record Contribution(UUID id, UUID goalId, LocalDate date, BigDecimal amount, String note, UUID transactionId,
                           UserId createdBy) {

    /** @param today «hoy» en el calendario del espacio */
    public static Contribution create(UUID id, SavingsGoal goal, LocalDate date, BigDecimal amount, String note, UserId createdBy,
                                      LocalDate today) {
        if (amount == null) {
            throw new ValidationException("amount", "El monto es obligatorio");
        }
        BigDecimal clean = new Money(amount, goal.currency()).amount();
        if (clean.signum() == 0) {
            throw new BusinessRuleException("AMOUNT_MUST_BE_POSITIVE", "El monto del aporte no puede ser cero");
        }
        if (goal.saved().add(clean).signum() < 0) {
            throw new ValidationException("amount", "No puedes retirar más de lo ahorrado: " + goal.saved().toPlainString());
        }
        if (date.isAfter(today)) {
            throw new ValidationException("date", "Un aporte no puede tener fecha futura");
        }
        return new Contribution(id, goal.id(), date, clean, Inputs.text("note", note, Inputs.MAX_NOTE), null, createdBy);
    }

    public boolean isWithdrawal() {
        return amount.signum() < 0;
    }

    /** El que movió dinero se borra con su movimiento, y quitar uno no puede dejar la meta en negativo. */
    public void requireDeletable(SavingsGoal goal) {
        if (transactionId != null) {
            throw new ValidationException("contributionId",
                    "Este aporte movió dinero entre tus cuentas: borra su movimiento y se irá con él");
        }
        if (!isWithdrawal() && goal.saved().subtract(amount).signum() < 0) {
            throw new ValidationException("contributionId", "Hay retiros que dependen de este aporte: bórralos primero");
        }
    }

    public Contribution withTransaction(UUID id) {
        return new Contribution(this.id, goalId, date, amount, note, id, createdBy);
    }

    /** Lo que quedó en el movimiento real después de corregirlo; el signo no cambia. */
    public Contribution corrected(LocalDate newDate, BigDecimal movedAmount, String newNote) {
        return new Contribution(id, goalId, newDate, isWithdrawal() ? movedAmount.negate() : movedAmount, newNote, transactionId, createdBy);
    }

    /** ¿Es la misma petición repetida? */
    public boolean sameRequest(UUID goal, BigDecimal requested, LocalDate requestedDate, String requestedNote, boolean real) {
        return goalId.equals(goal) && requested != null && amount.compareTo(requested) == 0
                && (requestedDate == null || requestedDate.equals(date))
                && Objects.equals(note, Inputs.text("note", requestedNote, Inputs.MAX_NOTE)) && real == (transactionId != null);
    }
}
