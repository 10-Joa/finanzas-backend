package com.finanzas.savings.domain;

import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.util.UUID;

/** Rubro del presupuesto de una meta (pasajes, hospedaje). */
public record GoalItem(UUID id, UUID goalId, String name, BigDecimal amount, int sortOrder) {

    public static GoalItem create(SavingsGoal goal, String name, BigDecimal amount, Integer order) {
        return new GoalItem(UUID.randomUUID(), goal.id(), null, null, 0).revise(goal, name, amount, order);
    }

    public GoalItem revise(SavingsGoal goal, String newName, BigDecimal newAmount, Integer order) {
        if (newAmount == null) {
            throw new ValidationException("amount", "El monto es obligatorio");
        }
        return new GoalItem(id, goalId, Inputs.name(newName), Inputs.notNegative("amount", newAmount, goal.currency()),
                order == null ? sortOrder : order);
    }
}
