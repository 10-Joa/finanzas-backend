package com.finanzas.budgets.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.budgets.application.port.in.BudgetCommand;
import com.finanzas.budgets.application.port.out.BudgetRepository;
import com.finanzas.budgets.domain.Budget;
import com.finanzas.identity.api.CardCriterion;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettings;
import com.finanzas.identity.support.Expect;
import com.finanzas.identity.support.PassThroughTransactionRunner;
import com.finanzas.identity.support.RecordingEventPublisher;
import com.finanzas.identity.support.TestClock;
import com.finanzas.ledger.api.AccountName;
import com.finanzas.ledger.api.CategoryInfo;
import com.finanzas.ledger.api.LedgerCatalog;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Currency;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class BudgetsServiceTest {

    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final UserId user = new UserId(UUID.randomUUID());
    private final WorkspaceAccess editor = new WorkspaceAccess(ws, user, WorkspaceRole.EDITOR);
    private final Map<UUID, CategoryInfo> categories = new HashMap<>();
    private final Map<UUID, Budget> saved = new LinkedHashMap<>();
    private final RecordingEventPublisher events = new RecordingEventPublisher();
    private final PassThroughTransactionRunner tx = new PassThroughTransactionRunner();

    private final LedgerCatalog catalog = new LedgerCatalog() {
        @Override
        public Flux<AccountName> accounts(WorkspaceAccess access) {
            return Flux.empty();
        }

        @Override
        public Flux<CategoryInfo> categories(WorkspaceAccess access) {
            return Flux.fromIterable(categories.values());
        }

        @Override
        public Mono<CategoryInfo> findCategory(WorkspaceAccess access, UUID id) {
            return Mono.justOrEmpty(categories.get(id));
        }
    };

    private final BudgetRepository repository = new BudgetRepository() {
        @Override
        public Flux<Budget> findByMonth(WorkspaceId w, YearMonth month) {
            return Flux.fromIterable(saved.values()).filter(b -> b.month().equals(month));
        }

        @Override
        public Mono<Budget> find(WorkspaceId w, UUID category, YearMonth month) {
            return findByMonth(w, month).filter(b -> b.categoryId().equals(category)).next();
        }

        @Override
        public Mono<Budget> findById(WorkspaceId w, UUID id) {
            return Mono.justOrEmpty(saved.get(id));
        }

        @Override
        public Mono<Budget> upsert(Budget b) {
            saved.put(b.id(), b);
            return Mono.just(b);
        }

        @Override
        public Mono<Void> delete(WorkspaceId w, UUID id) {
            return Mono.fromRunnable(() -> saved.remove(id));
        }

        @Override
        public Mono<Boolean> existsWithCategory(WorkspaceId w, UUID category) {
            return Mono.just(saved.values().stream().anyMatch(b -> b.categoryId().equals(category)));
        }
    };

    private final BudgetsService service = new BudgetsService(repository, catalog, id -> Mono.just(new WorkspaceSettings(id,
            Currency.getInstance("PEN"), ZoneId.of("America/Lima"), DayOfWeek.MONDAY, CardCriterion.ON_PAYMENT)), tx,
            new ChangeLog(events, tx, new TestClock()));

    private UUID category(String kind, boolean archived) {
        UUID id = UUID.randomUUID();
        categories.put(id, new CategoryInfo(id, null, "C", kind, archived));
        return id;
    }

    private Budget set(UUID category, String month, String limit) {
        return service.upsert(editor, new BudgetCommand(category, month, limit == null ? null : new BigDecimal(limit))).block();
    }

    @Test
    void hay_uno_por_categoria_y_mes() {
        UUID food = category("EXPENSE", false);
        Budget first = set(food, "2026-12", "800");
        Budget changed = set(food, "2026-12", "900.005");
        set(food, "2027-01", "0");
        assertThat(changed.id()).isEqualTo(first.id());
        assertThat(changed.limitAmount()).isEqualByComparingTo("900.01");
        assertThat(service.list(editor, "2026-12").collectList().block()).containsExactly(changed);
        assertThat(events.published()).extracting("action").containsExactly("CREATE", "UPDATE", "CREATE");
    }

    @Test
    void solo_categorias_de_egresos_del_espacio_y_sin_archivar() {
        assertThat(Expect.thrown(BusinessRuleException.class, () -> set(category("INCOME", false), "2026-12", "1")).code())
                .isEqualTo("CATEGORY_KIND_MISMATCH");
        assertThat(Expect.thrown(ValidationException.class, () -> set(UUID.randomUUID(), "2026-12", "1")).field()).isEqualTo("categoryId");
        Expect.thrown(ValidationException.class, () -> set(category("EXPENSE", true), "2026-12", "1"));
        Expect.thrown(ValidationException.class, () -> set(null, "2026-12", "1"));
    }

    @Test
    void uno_existente_se_corrige_aunque_la_categoria_se_archivara() {
        UUID food = category("EXPENSE", false);
        set(food, "2026-12", "800");
        categories.put(food, new CategoryInfo(food, null, "C", "EXPENSE", true));
        assertThat(set(food, "2026-12", "10").limitAmount()).isEqualByComparingTo("10");
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {"2026-13,1,month", "2026-1,1,month", "null,1,month", "2026-12,-1,limitAmount", "2026-12,null,limitAmount",
            "2026-12,1000000000000,limitAmount", "2026-12,1E100000000,limitAmount"})
    void valida_mes_y_limite(String month, String limit, String field) {
        UUID food = category("EXPENSE", false);
        assertThat(Expect.thrown(ValidationException.class, () -> set(food, month, limit)).field()).isEqualTo(field);
    }

    @Test
    void borra_y_exige_editor() {
        UUID food = category("EXPENSE", false);
        Budget b = set(food, "2026-12", "800");
        WorkspaceAccess viewer = new WorkspaceAccess(ws, user, WorkspaceRole.VIEWER);
        assertThat(service.list(viewer, "2026-12").collectList().block()).hasSize(1);
        Expect.thrown(ForbiddenException.class, () -> service.delete(viewer, b.id()).block());
        Expect.thrown(ForbiddenException.class, () -> service.upsert(viewer, new BudgetCommand(food, "2026-12", BigDecimal.ONE)).block());
        assertThat(service.isCategoryInUse(ws, food).block()).isTrue();
        service.delete(editor, b.id()).block();
        assertThat(service.isCategoryInUse(ws, food).block()).isFalse();
        Expect.thrown(NotFoundException.class, () -> service.delete(editor, b.id()).block());
    }
}
