package com.finanzas.savings.domain;

import java.math.BigDecimal;
import java.util.UUID;

/** Lugar por visitar. {@code estimatedCost} es informativo: no suma al objetivo. */
public record GoalPlace(UUID id, UUID goalId, String name, String note, BigDecimal estimatedCost, boolean visited,
                        int sortOrder) {

    public static GoalPlace create(SavingsGoal goal, String name, String note, BigDecimal cost, Boolean visited, Integer order) {
        return new GoalPlace(UUID.randomUUID(), goal.id(), null, null, null, false, 0)
                .revise(goal, name, note, cost, visited, order);
    }

    /** {@code visited} y {@code order} null conservan lo que tenía. */
    public GoalPlace revise(SavingsGoal goal, String newName, String newNote, BigDecimal cost, Boolean newVisited, Integer order) {
        return new GoalPlace(id, goalId, Inputs.name(newName), Inputs.text("note", newNote, Inputs.MAX_NOTE),
                Inputs.notNegative("estimatedCost", cost, goal.currency()), newVisited == null ? visited : newVisited,
                order == null ? sortOrder : order);
    }
}
