package com.finanzas.budgets.adapter.in.web;

import com.finanzas.budgets.adapter.in.web.dto.BudgetRequest;
import com.finanzas.budgets.adapter.in.web.dto.BudgetResponse;
import com.finanzas.budgets.application.port.in.BudgetCommand;
import com.finanzas.budgets.application.port.in.ManageBudgetsUseCase;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.shared.web.CurrentWorkspace;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de entrada HTTP de presupuestos. El espacio sale de {@code @CurrentWorkspace}; el rol lo exige el caso de uso. */
@RestController
@RequestMapping("/api/v1/budgets")
class BudgetController {

    private final ManageBudgetsUseCase budgets;

    BudgetController(ManageBudgetsUseCase budgets) {
        this.budgets = budgets;
    }

    @GetMapping
    Flux<BudgetResponse> list(@CurrentWorkspace WorkspaceAccess access, @RequestParam(required = false) String month) {
        return budgets.list(access, month).map(BudgetResponse::of);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Mono<BudgetResponse> upsert(@CurrentWorkspace WorkspaceAccess access, @Valid @RequestBody BudgetRequest body) {
        return budgets.upsert(access, new BudgetCommand(body.categoryId(), body.month(), body.limitAmount())).map(BudgetResponse::of);
    }

    @DeleteMapping("/{budgetId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> delete(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID budgetId) {
        return budgets.delete(access, budgetId);
    }
}
