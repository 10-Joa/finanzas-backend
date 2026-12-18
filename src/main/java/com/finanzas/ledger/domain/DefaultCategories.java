package com.finanzas.ledger.domain;

import com.finanzas.shared.domain.WorkspaceId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Categorías con las que nace un espacio. «Proyectos» e «Intereses y comisiones» las usan los pasos de proyectos y de
 * compras en cuotas. El orden de esta lista es el orden en que se muestran.
 */
public final class DefaultCategories {

    public static final List<String> EXPENSE = List.of("Comida", "Servicios", "Transporte", "Salud", "Hogar", "Compras",
            "Educación", "Diezmo y donaciones", "Ocio", "Proyectos", "Intereses y comisiones", "Otros");
    public static final List<String> INCOME = List.of("Sueldo", "Negocio", "Devoluciones", "Otros ingresos");

    private DefaultCategories() {
    }

    public static List<Category> forWorkspace(WorkspaceId workspaceId) {
        List<Category> all = new ArrayList<>(EXPENSE.size() + INCOME.size());
        EXPENSE.forEach(name -> all.add(new Category(UUID.randomUUID(), workspaceId, null, name, CategoryKind.EXPENSE, false)));
        INCOME.forEach(name -> all.add(new Category(UUID.randomUUID(), workspaceId, null, name, CategoryKind.INCOME, false)));
        return all;
    }
}
