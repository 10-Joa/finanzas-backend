package com.finanzas.ledger.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.ledger.domain.MovementKey;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.PostgresDatabase;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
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
class R2dbcTransactionRepositoryTest {

    private static final DatabaseClient DB = PostgresDatabase.client();

    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final WorkspaceId other = new WorkspaceId(UUID.randomUUID());
    private final UserId user = new UserId(UUID.randomUUID());

    private static void sql(String statement) {
        DB.sql(statement).fetch().rowsUpdated().block();
    }

    @BeforeEach
    void seed() {
        for (WorkspaceId w : List.of(ws, other)) {
            sql("INSERT INTO workspaces (id, name, base_currency, timezone) VALUES ('" + w.value() + "', 'Hogar', 'PEN', 'America/Lima')");
        }
        sql("INSERT INTO users (id, email, password_hash, name) VALUES ('" + user.value() + "', '" + user.value() + "@correo.com', 'h', 'Ana')");
    }

    private final R2dbcTransactionRepository repository = new R2dbcTransactionRepository(DB);

    private UUID insert(WorkspaceId w, String date, String amount, String note) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO accounts (id, workspace_id, name, type, currency) VALUES ('" + id + "', '" + w.value() + "', '" + id + "', 'CASH', 'PEN')");
        sql("INSERT INTO categories (id, workspace_id, name, kind) VALUES ('" + id + "', '" + w.value() + "', '" + id + "', 'EXPENSE')");
        sql("INSERT INTO transactions (id, workspace_id, created_by, type, date, amount, account_id, category_id, exchange_rate, amount_base, note) VALUES ('"
                + id + "', '" + w.value() + "', '" + user.value() + "', 'EXPENSE', '" + date + "', " + amount + ", '" + id + "', '" + id + "', 1, "
                + amount + ", " + (note == null ? "NULL" : "'" + note + "'") + ")");
        return id;
    }

    private final TransactionalOperator tx = TransactionalOperator.create(new R2dbcTransactionManager(DB.getConnectionFactory()));

    private static Transaction withAmount(Transaction t, String amount) {
        return new Transaction(t.id(), t.workspaceId(), t.date(), t.type(), t.status(), Money.of(amount, "PEN"), t.accountId(), t.toAccountId(),
                t.toAmount(), t.exchangeRate(), t.amountBase(), t.categoryId(), t.note(), t.projectId(), t.projectItemId(), t.createdBy(),
                t.createdAt(), t.version(), t.idempotency());
    }

    @Test
    void dos_cambios_a_la_vez_no_se_pisan() {
        UUID id = insert(ws, "2026-12-01", "100", "a");
        CountDownLatch reserved = new CountDownLatch(1);
        Mono<Transaction> edit = tx.transactional(repository.findByIdForUpdate(ws, id).doOnNext(t -> reserved.countDown())
                .delayElement(Duration.ofMillis(400)).flatMap(t -> repository.update(withAmount(t, "150"))));
        Mono<Transaction> second = Mono.fromCallable(() -> reserved.await(10, TimeUnit.SECONDS)).subscribeOn(Schedulers.boundedElastic())
                .then(Mono.defer(() -> tx.transactional(repository.findByIdForUpdate(ws, id))));
        assertThat(Mono.zip(edit, second).block().getT2().amount()).isEqualTo(Money.of("150", "PEN"));
    }

    @Test
    void lo_que_otra_persona_acaba_de_borrar_ya_no_se_puede_cambiar() {
        UUID id = insert(ws, "2026-12-01", "100", "a");
        CountDownLatch reserved = new CountDownLatch(1);
        Mono<Boolean> delete = tx.transactional(repository.findByIdForUpdate(ws, id).doOnNext(t -> reserved.countDown())
                .delayElement(Duration.ofMillis(400)).flatMap(t -> repository.markDeleted(ws, id, Instant.now()))).thenReturn(true);
        Mono<Boolean> late = Mono.fromCallable(() -> reserved.await(10, TimeUnit.SECONDS)).subscribeOn(Schedulers.boundedElastic())
                .then(Mono.defer(() -> tx.transactional(repository.findByIdForUpdate(ws, id)))).hasElement();
        assertThat(Mono.zip(delete, late).block().getT2()).isFalse();
        assertThat(repository.findByIdForUpdate(other, insert(ws, "2026-12-01", "1", "b")).block()).isNull();
    }

    @Test
    void no_se_registra_en_una_cuenta_que_se_esta_borrando() {
        UUID id = insert(ws, "2026-12-01", "100", "a");   // la cuenta tiene el mismo id
        R2dbcAccountRepository accounts = new R2dbcAccountRepository(DB);
        CountDownLatch reserved = new CountDownLatch(1);
        Mono<Boolean> delete = tx.transactional(accounts.findByIdForUpdate(ws, id).doOnNext(a -> reserved.countDown())
                .delayElement(Duration.ofMillis(400)).flatMap(a -> accounts.markDeleted(ws, id, Instant.now()))).thenReturn(true);
        Mono<Boolean> register = Mono.fromCallable(() -> reserved.await(10, TimeUnit.SECONDS)).subscribeOn(Schedulers.boundedElastic())
                .then(Mono.defer(() -> tx.transactional(accounts.findByIdForShare(ws, id)))).hasElement();
        assertThat(Mono.zip(delete, register).block().getT2()).isFalse();
    }

    @Test
    void borra_varios_y_restaura_uno_sin_tocar_otro_espacio() {
        UUID a = insert(ws, "2026-12-01", "5", "a");
        UUID b = insert(ws, "2026-12-02", "6", null);
        UUID foreign = insert(other, "2026-12-01", "5", "a");
        Transaction before = repository.findById(ws, a).block();
        repository.restore(ws, a).block();
        assertThat(repository.findById(ws, a).block()).isEqualTo(before);   // sin borrar no hay nada que restaurar

        repository.markAllDeleted(ws, List.of(a, b, foreign), Instant.now()).block();
        assertThat(repository.findById(ws, a).block()).isNull();
        assertThat(repository.findById(ws, b).block()).isNull();
        assertThat(repository.findById(other, foreign).block()).isNotNull();

        assertThat(repository.findDeleted(ws, a).block()).usingRecursiveComparison().ignoringFields("version").isEqualTo(before);
        assertThat(repository.findDeleted(other, a).block()).isNull();
        assertThat(repository.findDeleted(other, foreign).block()).isNull();
        repository.restore(other, a).block();
        assertThat(repository.findById(ws, a).block()).isNull();
        repository.restore(ws, a).block();
        assertThat(repository.findById(ws, a).block()).usingRecursiveComparison().ignoringFields("version").isEqualTo(before);
    }

    @Test
    void encuentra_los_pendientes_de_una_regla() {
        UUID planned = insert(ws, "2026-12-01", "5", "a");
        UUID weekly = insert(ws, "2026-12-01", "5", "a");
        UUID posted = insert(ws, "2026-12-01", "5", "a");
        UUID deleted = insert(ws, "2026-12-01", "5", "a");
        UUID another = insert(ws, "2026-12-01", "5", "a");
        UUID foreign = insert(other, "2026-12-01", "5", "a");
        insert(ws, "2026-12-01", "5", "sin clave");
        sql("UPDATE transactions SET status = 'PLANNED' WHERE id <> '" + posted + "'");
        key(planned, "rule:1:2026-12");
        key(weekly, "rule:1:2026-W52");
        key(posted, "rule:1:2026-11");
        key(deleted, "rule:1:2026-10");
        key(another, "rule:12:2026-12");
        key(foreign, "rule:1:2026-12");
        repository.markDeleted(ws, deleted, Instant.now()).block();

        assertThat(repository.findPlannedIds(ws, "rule:1:").collectList().block()).containsExactlyInAnyOrder(planned, weekly);
    }

    private static void key(UUID id, String key) {
        sql("UPDATE transactions SET idempotency_key = '" + key + "' WHERE id = '" + id + "'");
    }

    @Test
    void entrega_fecha_monto_y_nota_de_los_vigentes_del_rango() {
        insert(ws, "2026-11-30", "1", "antes");
        insert(ws, "2026-12-01", "5.50", "Taxi");
        insert(ws, "2026-12-31", "7", null);
        insert(ws, "2027-01-01", "1", "después");
        UUID deleted = insert(ws, "2026-12-10", "9", "borrado");
        repository.markAllDeleted(ws, List.of(deleted), Instant.now()).block();
        insert(other, "2026-12-10", "9", "ajeno");
        assertThat(repository.findKeys(ws, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)).collectList().block()).containsExactlyInAnyOrder(
                new MovementKey(LocalDate.of(2026, 12, 1), new BigDecimal("5.5"), "Taxi"), new MovementKey(LocalDate.of(2026, 12, 31), new BigDecimal("7"), ""));
    }
}
