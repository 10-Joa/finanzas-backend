package com.finanzas.projects.support;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.api.AccountInfo;
import com.finanzas.ledger.api.LedgerFacade;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.ledger.api.ScheduledData;
import com.finanzas.projects.application.port.out.ProjectPaymentsQueryPort;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Ledger de mentira: guarda los movimientos y también responde lo que projects lee de ellos. */
public class FakeProjectLedger implements LedgerFacade, ProjectPaymentsQueryPort {

    public final UUID projectsCategory = UUID.randomUUID();
    public final List<RegisteredTransaction> movements = new ArrayList<>();
    public final List<String> keys = new ArrayList<>();

    @Override
    public Mono<RegisteredTransaction> registerScheduled(WorkspaceAccess access, NewTransaction t, String key) {
        return Mono.fromSupplier(() -> {
            if (t.amount().signum() <= 0) {
                throw new BusinessRuleException("AMOUNT_MUST_BE_POSITIVE", "El monto debe ser mayor que cero");
            }
            RegisteredTransaction saved = new RegisteredTransaction(UUID.randomUUID(), t.type(), t.status() == null ? "POSTED" : t.status(),
                    t.date(), t.amount(), "PEN", null, null, t.accountId(), t.toAccountId(), t.toAmount(), t.categoryId(), t.note(), t.projectId(),
                    t.projectItemId(), access.userId().value(), Instant.EPOCH, 0);
            movements.add(saved);
            keys.add(key);
            return saved;
        });
    }

    @Override
    public Flux<RegisteredTransaction> plannedExpensesOfProject(WorkspaceAccess access, UUID projectId) {
        return Flux.fromIterable(movements).filter(m -> projectId.equals(m.projectId()) && m.status().equals("PLANNED"));
    }

    @Override
    public Mono<UUID> expenseCategoryNamed(WorkspaceAccess access, String spanish, String english) {
        return spanish.equals("Proyectos") ? Mono.just(projectsCategory) : Mono.empty();
    }

    @Override
    public Mono<Totals> totals(WorkspaceId workspaceId, UUID projectId) {
        Map<UUID, BigDecimal> byItem = new HashMap<>();
        BigDecimal without = BigDecimal.ZERO;
        for (RegisteredTransaction m : movements) {
            if (projectId.equals(m.projectId()) && m.status().equals("POSTED")) {
                if (m.projectItemId() == null) {
                    without = without.add(m.amount());
                } else {
                    byItem.merge(m.projectItemId(), m.amount(), BigDecimal::add);
                }
            }
        }
        return Mono.just(new Totals(byItem, without));
    }

    @Override
    public Mono<Boolean> projectHasMovements(WorkspaceId workspaceId, UUID projectId) {
        return Mono.fromSupplier(() -> movements.stream().anyMatch(m -> projectId.equals(m.projectId())));
    }

    @Override
    public Mono<Boolean> itemHasMovements(WorkspaceId workspaceId, UUID itemId) {
        return Mono.fromSupplier(() -> movements.stream().anyMatch(m -> itemId.equals(m.projectItemId())));
    }

    @Override
    public Mono<RegisteredTransaction> registerTransaction(WorkspaceAccess access, NewTransaction t, String key) {
        throw unused();
    }

    @Override
    public Mono<Void> checkReferences(WorkspaceAccess access, String type, UUID accountId, UUID categoryId, UUID current) {
        throw unused();
    }

    @Override
    public Mono<AccountInfo> findAccount(WorkspaceAccess access, UUID accountId) {
        throw unused();
    }

    @Override
    public Mono<BigDecimal> findExchangeRate(WorkspaceAccess access, Currency from, Currency to, LocalDate date) {
        throw unused();
    }

    @Override
    public Mono<RegisteredTransaction> findByIdempotencyKey(WorkspaceAccess access, String idempotencyKey) {
        return Mono.fromSupplier(() -> idempotencyKey == null || !keys.contains(idempotencyKey) ? null : movements.get(keys.indexOf(idempotencyKey)));
    }

    @Override
    public Mono<Void> deleteByIdempotencyKey(WorkspaceAccess access, String idempotencyKey) {
        throw unused();
    }

    private static UnsupportedOperationException unused() {
        return new UnsupportedOperationException("El módulo de proyectos no lo usa");
    }

    @Override
    public Mono<Void> deleteTransaction(WorkspaceAccess access, UUID transactionId) {
        throw new UnsupportedOperationException("Este módulo no lo usa");
    }

    @Override
    public Mono<Void> updateScheduled(WorkspaceAccess access, String keyPrefix, ScheduledData before, ScheduledData after) {
        throw new UnsupportedOperationException("Este módulo no lo usa");
    }

    @Override
    public Mono<RegisteredTransaction> findTransaction(WorkspaceAccess access, UUID transactionId) {
        throw new UnsupportedOperationException("Este módulo no lo usa");
    }
}
