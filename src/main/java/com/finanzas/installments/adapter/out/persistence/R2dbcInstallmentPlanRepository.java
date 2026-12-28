package com.finanzas.installments.adapter.out.persistence;

import com.finanzas.installments.application.port.out.InstallmentPlanRepository;
import com.finanzas.installments.domain.Installment;
import com.finanzas.installments.domain.InstallmentPlan;
import com.finanzas.installments.domain.InstallmentStatus;
import com.finanzas.installments.domain.InterestType;
import com.finanzas.installments.domain.PaymentKeys;
import com.finanzas.installments.domain.ScheduleGenerator;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.Readable;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Adaptador de salida: planes y cuotas en PostgreSQL. Toda sentencia lleva workspace_id. La moneda no se guarda: es la de
 * la tarjeta, y por eso la lectura se une con accounts. La parte de capital de cada cuota tampoco: se calcula igual que al
 * crear el plan.
 */
@Repository
class R2dbcInstallmentPlanRepository implements InstallmentPlanRepository {

    private static final String SELECT = "SELECT p.id, p.workspace_id, p.card_account_id, p.description, "
            + "p.purchase_transaction_id, p.principal_amount, p.installments_count, p.interest_type, p.annual_rate, "
            + "p.first_due_date, a.currency FROM installment_plans p "
            + "JOIN accounts a ON a.id = p.card_account_id AND a.workspace_id = p.workspace_id "
            + "WHERE p.workspace_id = :ws AND p.deleted_at IS NULL ";

    private static final String SELECT_INSTALLMENTS = "SELECT i.plan_id, i.number, i.due_date, i.estimated_amount, "
            + "i.actual_amount, i.status, i.payment_transaction_id, i.interest_transaction_id, "
            + "COALESCE(t.idempotency_key LIKE '" + PaymentKeys.PAYMENT + "%', false) AS paid_separately FROM installments i "
            + "LEFT JOIN transactions t ON t.id = i.payment_transaction_id AND t.workspace_id = i.workspace_id "
            + "WHERE i.workspace_id = :ws ";

    private final DatabaseClient db;

    R2dbcInstallmentPlanRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<InstallmentPlan> save(InstallmentPlan p) {
        GenericExecuteSpec insert = db.sql("INSERT INTO installment_plans (id, workspace_id, card_account_id, description, "
                        + "purchase_transaction_id, principal_amount, installments_count, interest_type, annual_rate, "
                        + "first_due_date, status) VALUES (:id, :ws, :card, :description, :purchase, :principal, :count, "
                        + ":interest, :rate, :first, :status)")
                .bind("id", p.id())
                .bind("ws", p.workspaceId().value())
                .bind("card", p.cardAccountId())
                .bind("description", p.description())
                .bind("principal", p.principal().amount())
                .bind("count", p.installments().size())
                .bind("interest", p.interestType().name())
                .bind("first", p.firstDueDate())
                .bind("status", p.status().name());
        insert = bind(insert, "purchase", p.purchaseTransactionId(), UUID.class);
        insert = bind(insert, "rate", p.annualRate(), BigDecimal.class);
        return insert.fetch().rowsUpdated()
                .thenMany(Flux.fromIterable(p.installments()).concatMap(i -> insertInstallment(p, i)))
                .then(Mono.just(p));
    }

    private Mono<Long> insertInstallment(InstallmentPlan plan, Installment i) {
        return db.sql("INSERT INTO installments (workspace_id, plan_id, number, due_date, estimated_amount, status) "
                        + "VALUES (:ws, :plan, :number, :due, :estimated, :status)")
                .bind("ws", plan.workspaceId().value())
                .bind("plan", plan.id())
                .bind("number", i.number())
                .bind("due", i.dueDate())
                .bind("estimated", i.estimated().amount())
                .bind("status", i.status().name())
                .fetch().rowsUpdated();
    }

    @Override
    public Mono<InstallmentPlan> findById(WorkspaceId workspaceId, UUID id) {
        return findOne(workspaceId, id, "");
    }

    /** Las cuotas se leen DESPUÉS de obtener el bloqueo, en otra sentencia: así se ve lo que guardó quien iba delante. */
    @Override
    public Mono<InstallmentPlan> findByIdForUpdate(WorkspaceId workspaceId, UUID id) {
        return findOne(workspaceId, id, "FOR UPDATE OF p");
    }

    private Mono<InstallmentPlan> findOne(WorkspaceId workspaceId, UUID id, String lock) {
        return db.sql(SELECT + "AND p.id = :id " + lock)
                .bind("ws", workspaceId.value())
                .bind("id", id)
                .map(PlanRow::of)
                .one()
                .flatMap(plan -> db.sql(SELECT_INSTALLMENTS + "AND i.plan_id = :plan ORDER BY i.number")
                        .bind("ws", workspaceId.value())
                        .bind("plan", id)
                        .map(InstallmentRow::of)
                        .all().collectList()
                        .map(plan::toDomain));
    }

    @Override
    public Mono<Long> count(WorkspaceId workspaceId) {
        return db.sql("SELECT count(*) AS n FROM installment_plans WHERE workspace_id = :ws AND deleted_at IS NULL")
                .bind("ws", workspaceId.value())
                .map(row -> row.get("n", Long.class))
                .one();
    }

    @Override
    public Mono<Boolean> isPaymentOfOne(WorkspaceId workspaceId, UUID transactionId) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM transactions WHERE id = :id AND workspace_id = :ws AND idempotency_key LIKE '"
                        + PaymentKeys.PAYMENT + "%') AS found")
                .bind("id", transactionId)
                .bind("ws", workspaceId.value())
                .map(row -> Boolean.TRUE.equals(row.get("found", Boolean.class)))
                .one();
    }

    @Override
    public Mono<Void> forgetInterest(WorkspaceId workspaceId, UUID transactionId) {
        return db.sql("UPDATE installments SET interest_transaction_id = NULL, updated_at = now() "
                        + "WHERE interest_transaction_id = :interest AND workspace_id = :ws")
                .bind("interest", transactionId)
                .bind("ws", workspaceId.value())
                .fetch().rowsUpdated()
                .then();
    }

    @Override
    public Flux<InstallmentPlan> findAll(WorkspaceId workspaceId) {
        Mono<List<PlanRow>> plans = db.sql(SELECT + "ORDER BY p.created_at, p.id")
                .bind("ws", workspaceId.value())
                .map(PlanRow::of)
                .all().collectList();
        return plans.flatMapMany(rows -> rows.isEmpty() ? Flux.empty()
                : db.sql(SELECT_INSTALLMENTS + "ORDER BY i.number")
                .bind("ws", workspaceId.value())
                .map(InstallmentRow::of)
                .all().collectMultimap(InstallmentRow::planId)
                .flatMapIterable(byPlan -> rows.stream()
                        .map(plan -> plan.toDomain(new ArrayList<>(byPlan.getOrDefault(plan.id(), List.of())))).toList()));
    }

    @Override
    public Mono<Void> savePayment(InstallmentPlan plan, int number) {
        Installment paid = plan.installments().get(number - 1);
        GenericExecuteSpec update = db.sql("UPDATE installments SET status = :status, actual_amount = :actual, "
                        + "payment_transaction_id = :payment, interest_transaction_id = :interest, updated_at = now() WHERE plan_id = :plan AND number = :number AND workspace_id = :ws")
                .bind("status", paid.status().name())
                .bind("plan", plan.id())
                .bind("number", number)
                .bind("ws", plan.workspaceId().value());
        update = bind(update, "actual", paid.actual() == null ? null : paid.actual().amount(), BigDecimal.class);
        update = bind(update, "payment", paid.paymentTransactionId(), UUID.class);
        update = bind(update, "interest", paid.interestTransactionId(), UUID.class);
        return update.fetch().rowsUpdated()
                .then(Mono.defer(() -> updateStatus(plan.workspaceId(), plan.id(), plan.status().name())));
    }

    @Override
    public Flux<Reopened> reopenPaidWith(WorkspaceId workspaceId, UUID transactionId) {
        // La subconsulta da el interés de antes: RETURNING devuelve ya el valor nuevo
        return db.sql("UPDATE installments i SET status = 'PENDING', actual_amount = NULL, payment_transaction_id = NULL, "
                        + "interest_transaction_id = NULL, updated_at = now() FROM (SELECT id, interest_transaction_id FROM installments "
                        + "WHERE payment_transaction_id = :payment AND workspace_id = :ws FOR UPDATE) old "
                        + "WHERE i.id = old.id RETURNING i.plan_id, old.interest_transaction_id")
                .bind("payment", transactionId)
                .bind("ws", workspaceId.value())
                .map(row -> new Reopened(row.get("plan_id", UUID.class), row.get("interest_transaction_id", UUID.class)))
                .all().collectList()   // termina de leer antes de usar la conexión otra vez
                .flatMapMany(reopened -> Flux.fromStream(reopened.stream().map(Reopened::planId).distinct())
                        .concatMap(planId -> updateStatus(workspaceId, planId, "ACTIVE"))
                        .thenMany(Flux.fromIterable(reopened)));
    }

    private Mono<Void> updateStatus(WorkspaceId workspaceId, UUID planId, String status) {
        return db.sql("UPDATE installment_plans SET status = :status, updated_at = now(), version = version + 1 "
                        + "WHERE id = :id AND workspace_id = :ws")
                .bind("status", status)
                .bind("id", planId)
                .bind("ws", workspaceId.value())
                .fetch().rowsUpdated()
                .then();
    }

    @Override
    public Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at) {
        return db.sql("UPDATE installment_plans SET deleted_at = :at, updated_at = now(), version = version + 1 "
                        + "WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL")
                .bind("at", at.atOffset(ZoneOffset.UTC))
                .bind("id", id)
                .bind("ws", workspaceId.value())
                .fetch().rowsUpdated()
                .then();
    }

    @Override
    public Mono<Boolean> existsWithPurchase(WorkspaceId workspaceId, UUID transactionId) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM installment_plans WHERE workspace_id = :ws AND purchase_transaction_id = :purchase "
                        + "AND deleted_at IS NULL) AS found")
                .bind("ws", workspaceId.value())
                .bind("purchase", transactionId)
                .map(row -> Boolean.TRUE.equals(row.get("found", Boolean.class)))
                .one();
    }

    @Override
    public Mono<Boolean> existsActiveWithCard(WorkspaceId workspaceId, UUID accountId) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM installment_plans WHERE workspace_id = :ws AND card_account_id = :card "
                        + "AND status = 'ACTIVE' AND deleted_at IS NULL) AS found")
                .bind("ws", workspaceId.value())
                .bind("card", accountId)
                .map(row -> Boolean.TRUE.equals(row.get("found", Boolean.class)))
                .one();
    }

    private static <T> GenericExecuteSpec bind(GenericExecuteSpec spec, String name, T value, Class<T> type) {
        return value == null ? spec.bindNull(name, type) : spec.bind(name, value);
    }

    private record PlanRow(UUID id, WorkspaceId workspaceId, UUID cardAccountId, String description, UUID purchaseId,
                           Money principal, int count, InterestType interestType, BigDecimal annualRate, LocalDate firstDueDate) {

        static PlanRow of(Readable row) {
            return new PlanRow(row.get("id", UUID.class),
                    new WorkspaceId(row.get("workspace_id", UUID.class)),
                    row.get("card_account_id", UUID.class),
                    row.get("description", String.class),
                    row.get("purchase_transaction_id", UUID.class),
                    new Money(row.get("principal_amount", BigDecimal.class),
                            Currency.getInstance(row.get("currency", String.class).strip())),
                    row.get("installments_count", Integer.class),
                    InterestType.valueOf(row.get("interest_type", String.class)),
                    row.get("annual_rate", BigDecimal.class),
                    row.get("first_due_date", LocalDate.class));
        }

        InstallmentPlan toDomain(List<InstallmentRow> rows) {
            List<ScheduleGenerator.Share> shares = ScheduleGenerator.generate(principal, count, annualRate);
            List<Installment> installments = rows.stream().map(r -> new Installment(r.number(), r.dueDate(),
                    new Money(r.estimated(), principal.currency()), shares.get(r.number() - 1).principal(),
                    r.actual() == null ? null : new Money(r.actual(), principal.currency()), r.status(), r.paymentId(),
                    r.interestId(), r.separately())).toList();
            return new InstallmentPlan(id, workspaceId, cardAccountId, description, purchaseId, principal, interestType,
                    annualRate, firstDueDate, installments);
        }
    }

    private record InstallmentRow(UUID planId, int number, LocalDate dueDate, BigDecimal estimated, BigDecimal actual,
                                  InstallmentStatus status, UUID paymentId, UUID interestId, boolean separately) {

        static InstallmentRow of(Readable row) {
            return new InstallmentRow(row.get("plan_id", UUID.class),
                    row.get("number", Integer.class),
                    row.get("due_date", LocalDate.class),
                    row.get("estimated_amount", BigDecimal.class),
                    row.get("actual_amount", BigDecimal.class),
                    InstallmentStatus.valueOf(row.get("status", String.class)),
                    row.get("payment_transaction_id", UUID.class),
                    row.get("interest_transaction_id", UUID.class),
                    Boolean.TRUE.equals(row.get("paid_separately", Boolean.class)));
        }
    }
}
