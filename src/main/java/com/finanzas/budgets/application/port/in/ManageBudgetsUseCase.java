package com.finanzas.budgets.application.port.in;

import com.finanzas.budgets.domain.Budget;
import com.finanzas.identity.api.WorkspaceAccess;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Presupuestos por categoría. Leer: VIEWER; escribir: EDITOR. */
public interface ManageBudgetsUseCase {

    /** Los del mes, por nombre de categoría. */
    Flux<Budget> list(WorkspaceAccess access, String month);

    /** Lo crea o, si esa categoría ya tenía uno ese mes, le cambia el límite. */
    Mono<Budget> upsert(WorkspaceAccess access, BudgetCommand command);

    Mono<Void> delete(WorkspaceAccess access, UUID budgetId);
}
