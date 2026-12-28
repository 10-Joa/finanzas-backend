package com.finanzas.installments.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.installments.application.port.out.InstallmentPlanRepository;
import com.finanzas.installments.domain.InstallmentPlan;
import com.finanzas.installments.domain.InterestType;
import com.finanzas.installments.domain.PlanDraft;
import com.finanzas.installments.domain.PlanStatus;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.PostgresDatabase;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.connection.R2dbcTransactionManager;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.transaction.reactive.TransactionalOperator;
import org.testcontainers.junit.jupiter.Testcontainers;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Testcontainers(disabledWithoutDocker = true)
class R2dbcInstallmentPlanRepositoryTest {

    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final WorkspaceId other = new WorkspaceId(UUID.randomUUID());
    private final UUID user = UUID.randomUUID();
    private final UUID card = UUID.randomUUID();
    private final UUID bank = UUID.randomUUID();
    private DatabaseClient db;
    private R2dbcInstallmentPlanRepository repository;

    @BeforeEach
    void setUp() {
        db = PostgresDatabase.client();
        repository = new R2dbcInstallmentPlanRepository(db);
        run("INSERT INTO users (id, name, email, password_hash) VALUES ('" + user + "', 'Ana', '" + user + "@correo.com', 'x')");
        for (WorkspaceId id : List.of(ws, other)) {
            run("INSERT INTO workspaces (id, name, base_currency, timezone) VALUES ('" + id.value() + "', 'Hogar', 'PEN', 'America/Lima')");
        }
        run("INSERT INTO accounts (id, workspace_id, name, type, currency) VALUES ('" + card + "', '" + ws.value() + "', 'Visa', 'CREDIT_CARD', 'USD'), ('"
                + bank + "', '" + ws.value() + "', 'Banco', 'SAVINGS', 'USD')");
    }

    private void run(String sql) {
        db.sql(sql).fetch().rowsUpdated().block();
    }

    private UUID transfer() {
        return transfer("installment-payment:");
    }

    private UUID transfer(String key) {
        UUID id = UUID.randomUUID();
        run("INSERT INTO transactions (id, workspace_id, date, type, status, amount, account_id, to_account_id, idempotency_key, created_by) VALUES ('" + id + "', '"
                + ws.value() + "', '2027-01-10', 'TRANSFER', 'POSTED', 100, '" + bank + "', '" + card + "', '" + key + id + "', '" + user + "')");
        return id;
    }

    private InstallmentPlan save(String rate, int count) {
        return repository.save(InstallmentPlan.create(ws, new PlanDraft(card, "Laptop", Money.of("1000", "USD"), count,
                rate == null ? InterestType.NONE : InterestType.RATE, rate == null ? null : new BigDecimal(rate),
                LocalDate.parse("2027-01-31"), null))).block();
    }

    private InstallmentPlan find(InstallmentPlan plan) {
        return repository.findById(ws, plan.id()).block();
    }

    @Test
    void guarda_y_lee_el_plan_con_su_cronograma() {
        InstallmentPlan simple = save(null, 3);
        InstallmentPlan withRate = save("0.2400", 12);
        assertThat(find(simple)).isEqualTo(simple);
        assertThat(find(withRate)).isEqualTo(withRate);
        InstallmentPlan estimated = repository.save(InstallmentPlan.create(ws, new PlanDraft(card, "Celular", Money.of("1000", "USD"), 3,
                InterestType.NONE, null, LocalDate.parse("2027-01-31"), Money.of("350", "USD")))).block();
        assertThat(find(estimated)).isEqualTo(estimated);
        assertThat(repository.findAll(ws).collectList().block()).containsExactly(simple, withRate, estimated);
        assertThat(repository.findAll(other).collectList().block()).isEmpty();
        assertThat(repository.findById(other, simple.id()).block()).isNull();
    }

    @Test
    void paga_termina_y_reabre() {
        InstallmentPlan plan = save(null, 1);
        assertThat(repository.existsActiveWithCard(ws, card).block()).isTrue();
        UUID payment = transfer();
        InstallmentPlan paid = plan.pay(1, Money.of("1010.50", "USD"), payment);
        repository.savePayment(paid, 1).block();
        assertThat(find(plan)).isEqualTo(paid);
        assertThat(paid.status()).isEqualTo(PlanStatus.DONE);
        assertThat(repository.existsActiveWithCard(ws, card).block()).isFalse();

        assertThat(repository.reopenPaidWith(other, payment).collectList().block()).isEmpty();
        assertThat(repository.reopenPaidWith(ws, UUID.randomUUID()).collectList().block()).isEmpty();
        assertThat(repository.reopenPaidWith(ws, payment).collectList().block()).hasSize(1);
        assertThat(find(plan)).isEqualTo(plan);
        assertThat(repository.existsActiveWithCard(ws, card).block()).isTrue();
    }

    @Test
    void al_borrar_el_pago_de_la_tarjeta_la_cuota_suelta_tambien_su_interes() {
        InstallmentPlan plan = save(null, 1);
        UUID payment = transfer("tarjeta:");
        UUID interest = transfer("installment-charge:");
        InstallmentPlan marked = plan.mark(1, Money.of("1010.50", "USD"), payment, interest);
        repository.savePayment(marked, 1).block();
        assertThat(find(plan)).isEqualTo(marked);
        assertThat(repository.reopenPaidWith(ws, payment).collectList().block())
                .containsExactly(new InstallmentPlanRepository.Reopened(plan.id(), interest));
        assertThat(find(plan)).isEqualTo(plan);
    }

    @Test
    void borrar_el_interes_deja_la_cuota_pagada_sin_el() {
        InstallmentPlan plan = save(null, 1);
        UUID payment = transfer("tarjeta:");
        UUID interest = transfer("installment-charge:");
        repository.savePayment(plan.mark(1, Money.of("1010.50", "USD"), payment, interest), 1).block();
        repository.forgetInterest(other, interest).block();
        assertThat(find(plan).installments().getFirst().interestTransactionId()).isEqualTo(interest);
        repository.forgetInterest(ws, interest).block();
        assertThat(find(plan).installments().getFirst().interestTransactionId()).isNull();
        assertThat(find(plan).installments().getFirst().isPaid()).isTrue();
    }

    @Test
    void distingue_el_pago_de_una_sola_cuota() {
        UUID own = transfer();
        assertThat(repository.isPaymentOfOne(ws, own).block()).isTrue();
        assertThat(repository.isPaymentOfOne(other, own).block()).isFalse();
        assertThat(repository.isPaymentOfOne(ws, transfer("tarjeta:")).block()).isFalse();
    }

    @Test
    void lo_borrado_no_se_ve_ni_ocupa_la_tarjeta() {
        InstallmentPlan plan = save(null, 3);
        repository.markDeleted(other, plan.id(), Instant.now()).block();
        assertThat(find(plan)).isNotNull();
        repository.markDeleted(ws, plan.id(), Instant.now()).block();
        assertThat(find(plan)).isNull();
        assertThat(repository.findAll(ws).collectList().block()).isEmpty();
        assertThat(repository.existsActiveWithCard(ws, card).block()).isFalse();
    }

    @Test
    void reconoce_la_compra_de_un_plan_aunque_este_terminado() {
        UUID purchase = transfer();
        InstallmentPlan plan = repository.save(InstallmentPlan.create(ws, new PlanDraft(card, "Laptop", Money.of("100", "USD"), 1,
                InterestType.NONE, null, LocalDate.parse("2027-01-31"), null)).withPurchase(purchase)).block();
        assertThat(repository.existsWithPurchase(ws, purchase).block()).isTrue();
        assertThat(repository.existsWithPurchase(other, purchase).block()).isFalse();
        assertThat(repository.existsWithPurchase(ws, transfer()).block()).isFalse();

        UUID payment = transfer();
        repository.savePayment(plan.pay(1, Money.of("100", "USD"), payment), 1).block();
        assertThat(repository.existsWithPurchase(ws, purchase).block()).isTrue();
        repository.markDeleted(ws, plan.id(), Instant.now()).block();
        assertThat(repository.existsWithPurchase(ws, purchase).block()).isFalse();
    }

    /** Dos pagos de la misma cuota a la vez: el segundo espera al primero y encuentra la cuota pagada. */
    @Test
    void dos_pagos_a_la_vez_solo_dejan_uno() {
        InstallmentPlan plan = save(null, 3);
        TransactionalOperator tx = TransactionalOperator.create(new R2dbcTransactionManager(db.getConnectionFactory()));
        List<UUID> payments = List.of(transfer(), transfer());
        List<String> results = Flux.fromIterable(payments).flatMap(payment -> tx.transactional(
                                repository.findByIdForUpdate(ws, plan.id())
                                        .map(locked -> locked.pay(1, Money.of("333.33", "USD"), payment))
                                        .delayElement(java.time.Duration.ofMillis(200))
                                        .flatMap(paid -> repository.savePayment(paid, 1).thenReturn("pagada")))
                        .onErrorResume(ConflictException.class, e -> Mono.just(e.code()))
                        .subscribeOn(Schedulers.boundedElastic()))
                .collectList().block();
        assertThat(results).containsExactlyInAnyOrder("pagada", "INSTALLMENT_ALREADY_PAID");
    }
}
