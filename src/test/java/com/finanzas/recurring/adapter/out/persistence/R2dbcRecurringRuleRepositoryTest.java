package com.finanzas.recurring.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.recurring.domain.RecurringRule;
import com.finanzas.recurring.domain.RuleDraft;
import com.finanzas.recurring.domain.RuleType;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.PostgresDatabase;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.connection.R2dbcTransactionManager;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.transaction.reactive.TransactionalOperator;
import org.testcontainers.junit.jupiter.Testcontainers;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Testcontainers(disabledWithoutDocker = true)
class R2dbcRecurringRuleRepositoryTest {

    private static final LocalDate TODAY = LocalDate.parse("2026-12-22");

    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final WorkspaceId other = new WorkspaceId(UUID.randomUUID());
    private final UUID account = UUID.randomUUID();
    private final UUID category = UUID.randomUUID();
    private DatabaseClient db;
    private R2dbcRecurringRuleRepository repository;

    @BeforeEach
    void setUp() {
        db = PostgresDatabase.client();
        repository = new R2dbcRecurringRuleRepository(db);
        for (WorkspaceId id : List.of(ws, other)) {
            run("INSERT INTO workspaces (id, name, base_currency, timezone) VALUES ('" + id.value() + "', 'Hogar', 'PEN', 'America/Lima')");
        }
        run("INSERT INTO accounts (id, workspace_id, name, type, currency) VALUES ('" + account + "', '" + ws.value() + "', 'Caja', 'CASH', 'PEN')");
        run("INSERT INTO categories (id, workspace_id, name, kind) VALUES ('" + category + "', '" + ws.value() + "', 'Gym', 'EXPENSE')");
    }

    private void run(String sql) {
        db.sql(sql).fetch().rowsUpdated().block();
    }

    private RuleDraft draft(String name, int day, String end, boolean active) {
        return new RuleDraft(name, RuleType.EXPENSE, new BigDecimal("50.25"), true, account, category, day, null,
                LocalDate.parse("2026-12-01"), end == null ? null : LocalDate.parse(end), active);
    }

    private RecurringRule save(String name, int day, String end, boolean active) {
        return repository.save(RecurringRule.create(ws, draft(name, day, end, active), TODAY)).block();
    }

    private List<String> due(String limit) {
        return repository.findDue(ws, LocalDate.parse(limit), 200).map(RecurringRule::name)
                .collectList().block();
    }

    @Test
    void dos_ediciones_a_la_vez_van_en_fila() {
        RecurringRule rule = save("Gimnasio", 5, null, true);
        TransactionalOperator tx = TransactionalOperator.create(new R2dbcTransactionManager(db.getConnectionFactory()));
        CountDownLatch reserved = new CountDownLatch(1);
        Mono<RecurringRule> first = tx.transactional(repository.findByIdForUpdate(ws, rule.id()).doOnNext(r -> reserved.countDown())
                .delayElement(Duration.ofMillis(400)).flatMap(r -> repository.update(r.revise(draft("Luz", 9, null, true), TODAY))));
        Mono<RecurringRule> second = Mono.fromCallable(() -> reserved.await(10, TimeUnit.SECONDS)).subscribeOn(Schedulers.boundedElastic())
                .then(Mono.defer(() -> tx.transactional(repository.findByIdForUpdate(ws, rule.id()))));
        assertThat(Mono.zip(first, second).block(Duration.ofSeconds(20)).getT2().name()).isEqualTo("Luz");
        assertThat(repository.findByIdForUpdate(other, rule.id()).block()).isNull();
    }

    @Test
    void guarda_lee_edita_y_borra_todos_los_campos() {
        RecurringRule rule = save("Gimnasio", 5, null, true);
        assertThat(repository.findById(ws, rule.id()).block()).isEqualTo(rule);

        RecurringRule revised = rule.revise(draft("Luz", 9, "2027-06-30", false), TODAY);
        repository.update(revised).block();
        assertThat(repository.findById(ws, rule.id()).block()).isEqualTo(revised);
        assertThat(repository.findById(other, rule.id()).block()).isNull();
        assertThat(repository.findAll(other).collectList().block()).isEmpty();

        repository.markDeleted(other, rule.id(), Instant.now()).block();
        assertThat(repository.findAll(ws).collectList().block()).hasSize(1);
        repository.markDeleted(ws, rule.id(), Instant.now()).block();
        assertThat(repository.findAll(ws).collectList().block()).isEmpty();
        assertThat(repository.existsWithCategory(ws, category).block()).isFalse();
    }

    @Test
    void solo_tocan_las_activas_no_terminadas_hasta_la_fecha_de_la_mas_atrasada_a_la_mas_reciente() {
        save("día 10", 10, null, true);
        save("día 5", 5, null, true);
        save("en pausa", 5, null, false);
        save("terminada", 5, "2026-12-03", true);
        save("día 20", 20, null, true);

        assertThat(due("2026-12-10")).containsExactly("día 5", "día 10");
        assertThat(due("2026-12-04")).isEmpty();
    }

    @Test
    void el_avance_se_guarda_una_sola_vez_y_no_pisa_una_edicion() {
        RecurringRule rule = save("Gimnasio", 5, null, true);
        LocalDate next = rule.advanced().pending();

        assertThat(repository.advance(rule, next).block()).isTrue();
        assertThat(repository.advance(rule, next).block()).isFalse();
        assertThat(repository.findById(ws, rule.id()).block().pending()).isEqualTo("2027-01-05");
    }

    @Test
    void sabe_que_cuentas_y_categorias_se_usan() {
        RecurringRule rule = save("Gimnasio", 5, "2026-12-31", true);
        assertThat(repository.existsRunningWithAccount(ws, account).block()).isTrue();
        assertThat(repository.existsRunningWithAccount(other, account).block()).isFalse();
        assertThat(repository.existsWithCategory(ws, category).block()).isTrue();

        repository.advance(rule, rule.advanced().pending()).block();   // pasó su fecha de fin
        assertThat(repository.existsRunningWithAccount(ws, account).block()).isFalse();
        assertThat(repository.existsWithCategory(ws, category).block()).isTrue();
    }

    @Test
    void guarda_y_lee_una_semanal() {
        RuleDraft weekly = new RuleDraft("Medicinas", RuleType.EXPENSE, new BigDecimal("400.00"), false, account, category, null,
                DayOfWeek.SUNDAY, TODAY, null, true);
        RecurringRule saved = repository.save(RecurringRule.create(ws, weekly, TODAY)).block();
        assertThat(repository.findById(ws, saved.id()).block()).isEqualTo(saved);
    }
}
