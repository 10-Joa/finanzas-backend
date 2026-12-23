package com.finanzas.budgets.application.port.out;

import com.finanzas.budgets.domain.Budget;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.YearMonth;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Toda consulta lleva el espacio. */
public interface BudgetRepository {

    Flux<Budget> findByMonth(WorkspaceId workspaceId, YearMonth month);

    Mono<Budget> find(WorkspaceId workspaceId, UUID categoryId, YearMonth month);

    Mono<Budget> findById(WorkspaceId workspaceId, UUID id);

    /** Inserta o, si la categoría ya tiene uno ese mes, cambia su límite. Devuelve el guardado, con el id que quedó. */
    Mono<Budget> upsert(Budget budget);

    Mono<Void> delete(WorkspaceId workspaceId, UUID id);

    Mono<Boolean> existsWithCategory(WorkspaceId workspaceId, UUID categoryId);
}
