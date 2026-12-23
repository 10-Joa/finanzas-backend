package com.finanzas.budgets.application.service;

import com.finanzas.budgets.application.port.in.BudgetCommand;
import com.finanzas.budgets.application.port.in.ManageBudgetsUseCase;
import com.finanzas.budgets.application.port.out.BudgetRepository;
import com.finanzas.budgets.domain.Budget;
import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.ledger.api.CategoryUsageContributor;
import com.finanzas.ledger.api.LedgerCatalog;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.YearMonth;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class BudgetsService implements ManageBudgetsUseCase, CategoryUsageContributor {

    private static final Logger log = LoggerFactory.getLogger(BudgetsService.class);

    private final BudgetRepository budgets;
    private final LedgerCatalog catalog;
    private final WorkspaceSettingsProvider settings;
    private final TransactionRunner tx;
    private final ChangeLog changes;

    BudgetsService(BudgetRepository budgets, LedgerCatalog catalog, WorkspaceSettingsProvider settings, TransactionRunner tx,
                   ChangeLog changes) {
        this.budgets = budgets;
        this.catalog = catalog;
        this.settings = settings;
        this.tx = tx;
        this.changes = changes;
    }

    @Override
    public Flux<Budget> list(WorkspaceAccess access, String month) {
        return Flux.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return budgets.findByMonth(access.workspaceId(), Budget.parseMonth(month));
        });
    }

    @Override
    public Mono<Budget> upsert(WorkspaceAccess access, BudgetCommand c) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            if (c.categoryId() == null) {
                throw new ValidationException("categoryId", "La categoría es obligatoria");
            }
            WorkspaceId ws = access.workspaceId();
            YearMonth month = Budget.parseMonth(c.month());
            return settings.find(ws).switchIfEmpty(Mono.error(() -> new NotFoundException("El espacio")))
                    .flatMap(space -> tx.inTransaction(budgets.find(ws, c.categoryId(), month)
                            .map(Optional::of).defaultIfEmpty(Optional.empty())
                            .flatMap(current -> requireExpenseCategory(access, c.categoryId(), current.isPresent())
                                    .then(Mono.defer(() -> budgets.upsert(current.isPresent()
                                            ? current.get().withLimit(c.limitAmount(), space.baseCurrency())
                                            : Budget.create(ws, c.categoryId(), month, c.limitAmount(), space.baseCurrency()))))
                                    .flatMap(saved -> (current.isEmpty() ? changes.created(access, "budget", saved.id(), saved)
                                            : changes.updated(access, "budget", saved.id(), current.get(), saved)).thenReturn(saved)))));
        }).doOnSuccess(saved -> log.info("Presupuesto guardado user={} workspace={} categoría={} mes={}",
                access.userId().value(), access.workspaceId().value(), saved.categoryId(), saved.month()));
    }

    @Override
    public Mono<Void> delete(WorkspaceAccess access, UUID budgetId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId ws = access.workspaceId();
            return tx.inTransaction(budgets.findById(ws, budgetId)
                    .switchIfEmpty(Mono.error(() -> new NotFoundException("El presupuesto")))
                    .flatMap(budget -> budgets.delete(ws, budgetId)
                            .then(Mono.defer(() -> changes.deleted(access, "budget", budgetId, budget)))));
        });
    }

    /** Una categoría con presupuestos no desaparece al borrarla: se archiva, y los presupuestos conservan su nombre. */
    @Override
    public Mono<Boolean> isCategoryInUse(WorkspaceId workspaceId, UUID categoryId) {
        return budgets.existsWithCategory(workspaceId, categoryId);
    }

    /** @param hadBudget si ya tenía uno ese mes, se le puede corregir aunque la categoría se haya archivado después */
    private Mono<Void> requireExpenseCategory(WorkspaceAccess access, UUID categoryId, boolean hadBudget) {
        return catalog.findCategory(access, categoryId)
                .filter(category -> !category.archived() || hadBudget)
                .switchIfEmpty(Mono.error(() -> new ValidationException("categoryId",
                        "La categoría no existe en este espacio o está archivada")))
                .flatMap(category -> "EXPENSE".equals(category.kind()) ? Mono.empty()
                        : Mono.error(new BusinessRuleException("CATEGORY_KIND_MISMATCH", "El presupuesto va sobre una categoría de egresos")));
    }
}
