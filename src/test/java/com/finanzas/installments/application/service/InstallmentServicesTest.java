package com.finanzas.installments.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.CardCriterion;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettings;
import com.finanzas.identity.support.Expect;
import com.finanzas.identity.support.PassThroughTransactionRunner;
import com.finanzas.identity.support.RecordingEventPublisher;
import com.finanzas.identity.support.TestClock;
import com.finanzas.installments.application.port.in.CreatePlanCommand;
import com.finanzas.installments.application.port.in.PayInstallmentCommand;
import com.finanzas.installments.domain.Installment;
import com.finanzas.installments.domain.InstallmentPlan;
import com.finanzas.installments.domain.InstallmentStatus;
import com.finanzas.installments.domain.PlanStatus;
import com.finanzas.installments.support.FakeInstallmentLedger;
import com.finanzas.installments.support.InMemoryInstallmentPlanRepository;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class InstallmentServicesTest {

    private static final LocalDate TODAY = LocalDate.parse("2026-12-07");

    private final TestClock clock = new TestClock();   // 2026-12-07 10:00 en Lima
    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final InMemoryInstallmentPlanRepository plans = new InMemoryInstallmentPlanRepository();
    private final FakeInstallmentLedger ledger = new FakeInstallmentLedger();
    private final WorkspaceToday today = new WorkspaceToday(id -> Mono.just(new WorkspaceSettings(id, Currency.getInstance("PEN"),
            ZoneId.of("America/Lima"), DayOfWeek.MONDAY, CardCriterion.ON_PAYMENT)), clock);
    private final PassThroughTransactionRunner tx = new PassThroughTransactionRunner();
    private final RecordingEventPublisher changeEvents = new RecordingEventPublisher();
    private final ChangeLog changes = new ChangeLog(changeEvents, tx, clock);
    private final InstallmentPlansService service = new InstallmentPlansService(plans, ledger, today, tx, clock, changes);
    private final PayInstallmentService payments = new PayInstallmentService(plans, ledger, today, tx, changes);
    private final InstallmentsLedgerHooks hooks = new InstallmentsLedgerHooks(plans, ledger);
    private final UUID card = ledger.account("PEN", true, false);
    private final UUID bank = ledger.account("PEN", false, false);
    private final UUID category = UUID.randomUUID();

    private WorkspaceAccess as(WorkspaceRole role) {
        return new WorkspaceAccess(ws, new UserId(UUID.randomUUID()), role);
    }

    private CreatePlanCommand command(UUID cardId, String amount, int count, String rate, boolean purchase, String purchaseDate) {
        return new CreatePlanCommand(cardId, "Laptop", new BigDecimal(amount), count, rate == null ? null : "RATE",
                rate == null ? null : new BigDecimal(rate), LocalDate.parse("2027-01-15"), purchase, category,
                purchaseDate == null ? null : LocalDate.parse(purchaseDate), null);
    }

    private InstallmentPlan create(String amount, int count, String rate) {
        return service.create(as(WorkspaceRole.EDITOR), command(card, amount, count, rate, false, null)).block();
    }

    private Installment pay(InstallmentPlan plan, int number, UUID from, String amount, String rate) {
        return payments.pay(as(WorkspaceRole.EDITOR), plan.id(), number, new PayInstallmentCommand(from, new BigDecimal(amount), null, null,
                rate == null ? null : new BigDecimal(rate))).block();
    }

    private NewTransaction movement(int index) {
        return ledger.movements.get(index);
    }

    @Test
    void crear_sin_registrar_la_compra_no_mueve_dinero() {
        InstallmentPlan plan = create("3400", 6, null);
        assertThat(plan.installments()).hasSize(6);
        assertThat(plan.purchaseTransactionId()).isNull();
        assertThat(ledger.movements).isEmpty();
        assertThat(service.get(as(WorkspaceRole.VIEWER), plan.id()).block()).isEqualTo(plan);
    }

    @Test
    void registrar_la_compra_es_un_solo_egreso_en_la_tarjeta_por_el_total() {
        InstallmentPlan plan = service.create(as(WorkspaceRole.EDITOR), command(card, "3400", 6, null, true, null)).block();
        assertThat(plan.purchaseTransactionId()).isNotNull();
        assertThat(ledger.movements).hasSize(1);
        assertThat(movement(0).type()).isEqualTo("EXPENSE");
        assertThat(movement(0).amount()).isEqualByComparingTo("3400");
        assertThat(movement(0).accountId()).isEqualTo(card);
        assertThat(movement(0).categoryId()).isEqualTo(category);
        assertThat(movement(0).date()).isEqualTo(TODAY);
    }

    @Test
    void la_primera_cuota_no_vence_antes_de_la_compra() {
        assertThat(Expect.thrown(ValidationException.class, () -> service.create(as(WorkspaceRole.EDITOR),
                command(card, "3400", 6, null, true, "2027-01-16")).block()).field()).isEqualTo("firstDueDate");
        assertThat(ledger.movements).isEmpty();
    }

    @Test
    void solo_sobre_una_tarjeta_vigente_del_espacio() {
        assertThat(Expect.thrown(BusinessRuleException.class, () -> service.create(as(WorkspaceRole.EDITOR),
                command(bank, "10", 1, null, false, null)).block()).code()).isEqualTo("NOT_A_CREDIT_CARD");
        for (UUID bad : new UUID[]{UUID.randomUUID(), ledger.account("PEN", true, true), null}) {
            assertThat(Expect.thrown(ValidationException.class, () -> service.create(as(WorkspaceRole.EDITOR),
                    command(bad, "10", 1, null, false, null)).block()).field()).isEqualTo("cardAccountId");
        }
    }

    @Test
    void lo_que_pasa_del_capital_es_un_egreso_de_intereses() {
        InstallmentPlan plan = create("3400", 6, null);

        Installment paid = pay(plan, 1, bank, "570.10", null);

        assertThat(paid.status()).isEqualTo(InstallmentStatus.PAID);
        assertThat(paid.actual().amount()).isEqualByComparingTo("570.10");
        assertThat(paid.paymentTransactionId()).isNotNull();
        assertThat(ledger.movements).hasSize(2);
        assertThat(movement(0).type()).isEqualTo("TRANSFER");
        assertThat(movement(0).amount()).isEqualByComparingTo("566.67");
        assertThat(movement(0).accountId()).isEqualTo(bank);
        assertThat(movement(0).toAccountId()).isEqualTo(card);
        assertThat(movement(0).toAmount()).isNull();
        assertThat(movement(0).date()).isEqualTo(TODAY);
        assertThat(movement(0).note()).isEqualTo("Laptop · cuota 1 de 6");
        assertThat(movement(1).type()).isEqualTo("EXPENSE");
        assertThat(movement(1).amount()).isEqualByComparingTo("3.43");
        assertThat(movement(1).accountId()).isEqualTo(bank);
        assertThat(movement(1).categoryId()).isEqualTo(ledger.interestCategory);
        assertThat(ledger.keys.get(1)).isEqualTo("installment-interest:" + paid.paymentTransactionId());
    }

    @Test
    void con_cuota_aproximada_el_interes_sale_de_la_resta_al_pagar() {
        InstallmentPlan plan = service.create(as(WorkspaceRole.EDITOR), new CreatePlanCommand(card, "Laptop", new BigDecimal("3400"), 6,
                null, null, LocalDate.parse("2027-01-15"), false, null, null, new BigDecimal("603"))).block();
        assertThat(plan.installments().get(0).estimated().amount()).isEqualByComparingTo("603");
        pay(plan, 1, bank, "610", null);
        assertThat(ledger.movements).extracting(NewTransaction::amount).containsExactly(new BigDecimal("566.67"), new BigDecimal("43.33"));
    }

    @Test
    void pagar_lo_estimado_o_menos_no_genera_intereses() {
        InstallmentPlan plan = create("300", 3, null);
        pay(plan, 1, bank, "100", null);
        pay(plan, 2, bank, "80", null);
        assertThat(ledger.movements).extracting(NewTransaction::type).containsExactly("TRANSFER", "TRANSFER");
        assertThat(movement(1).amount()).isEqualByComparingTo("80");
    }

    @Test
    void con_interes_a_la_tarjeta_solo_llega_el_capital() {
        InstallmentPlan plan = create("1000", 3, "0.24");
        for (Installment i : plan.installments()) {
            pay(plan, i.number(), bank, i.estimated().amount().toPlainString(), null);
        }
        BigDecimal toCard = ledger.movements.stream().filter(m -> m.type().equals("TRANSFER")).map(NewTransaction::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(toCard).isEqualByComparingTo("1000");
        assertThat(ledger.movements).filteredOn(m -> m.type().equals("EXPENSE")).hasSize(3);
        assertThat(service.get(as(WorkspaceRole.VIEWER), plan.id()).block().status()).isEqualTo(PlanStatus.DONE);
    }

    @Test
    void desde_otra_moneda_convierte_con_el_tipo_de_cambio() {
        UUID usdCard = ledger.account("USD", true, false);
        InstallmentPlan plan = service.create(as(WorkspaceRole.EDITOR), command(usdCard, "300", 3, null, false, null)).block();
        assertThat(Expect.thrown(BusinessRuleException.class, () -> pay(plan, 1, bank, "102", null)).code()).isEqualTo("EXCHANGE_RATE_REQUIRED");
        assertThat(Expect.thrown(ValidationException.class, () -> pay(plan, 1, bank, "102", "0")).field()).isEqualTo("exchangeRate");

        ledger.exchangeRate = new BigDecimal("3.70");
        pay(plan, 1, bank, "102", "3.75");
        assertThat(movement(0).amount()).isEqualByComparingTo("375");
        assertThat(movement(0).toAmount()).isEqualByComparingTo("100");
        assertThat(movement(1).amount()).isEqualByComparingTo("7.50");

        pay(plan, 2, bank, "100", null);
        assertThat(movement(2).amount()).isEqualByComparingTo("370");
    }

    @Test
    void no_se_paga_dos_veces_ni_con_datos_invalidos() {
        InstallmentPlan plan = create("300", 3, null);
        pay(plan, 1, bank, "100", null);
        assertThat(Expect.thrown(ConflictException.class, () -> pay(plan, 1, bank, "100", null)).code()).isEqualTo("INSTALLMENT_ALREADY_PAID");
        Expect.thrown(NotFoundException.class, () -> pay(plan, 4, bank, "100", null));
        assertThat(Expect.thrown(BusinessRuleException.class, () -> pay(plan, 2, bank, "0", null)).code()).isEqualTo("AMOUNT_MUST_BE_POSITIVE");
        assertThat(Expect.thrown(ValidationException.class, () -> pay(plan, 2, UUID.randomUUID(), "100", null)).field()).isEqualTo("fromAccountId");
        assertThat(ledger.movements).hasSize(1);
    }

    @Test
    void desde_otra_moneda_el_interes_usa_el_tipo_de_cambio_de_la_transferencia() {
        UUID usd = ledger.account("USD", false, false);
        InstallmentPlan plan = service.create(as(WorkspaceRole.EDITOR), command(card, "300", 3, null, false, null)).block();
        ledger.baseRate = new BigDecimal("4.00");
        pay(plan, 1, usd, "120", "0.25");
        assertThat(movement(1).type()).isEqualTo("EXPENSE");
        assertThat(movement(1).amount()).isEqualByComparingTo("5");
        assertThat(movement(1).exchangeRate()).isEqualByComparingTo("4.00");
    }

    @Test
    void borrar_el_movimiento_del_pago_reabre_la_cuota_y_quita_su_interes() {
        InstallmentPlan plan = create("100", 1, null);
        UUID payment = pay(plan, 1, bank, "103", null).paymentTransactionId();
        assertThat(hooks.isAccountInUse(ws, card).block()).isFalse();

        hooks.onTransactionDeleted(as(WorkspaceRole.EDITOR), UUID.randomUUID()).block();
        assertThat(ledger.deletedKeys).isEmpty();
        hooks.onTransactionDeleted(as(WorkspaceRole.EDITOR), payment).block();

        assertThat(ledger.deletedKeys).containsExactly("installment-interest:" + payment);
        assertThat(service.get(as(WorkspaceRole.VIEWER), plan.id()).block()).isEqualTo(plan);
        assertThat(hooks.isAccountInUse(ws, card).block()).isTrue();
    }

    @Test
    void la_compra_no_se_borra_mientras_exista_el_plan_aunque_este_terminado() {
        InstallmentPlan plan = service.create(as(WorkspaceRole.EDITOR), command(card, "100", 1, null, true, null)).block();
        Runnable deletePurchase = () -> hooks.onTransactionDeleted(as(WorkspaceRole.EDITOR), plan.purchaseTransactionId()).block();
        assertThat(Expect.thrown(ConflictException.class, deletePurchase::run).code()).isEqualTo("TRANSACTION_IN_USE");

        UUID payment = pay(plan, 1, bank, "100", null).paymentTransactionId();
        Expect.thrown(ConflictException.class, deletePurchase::run);   // deshacer el pago lo dejaría activo y sin compra
        hooks.onTransactionDeleted(as(WorkspaceRole.EDITOR), payment).block();
        Expect.thrown(ConflictException.class, deletePurchase::run);
        service.delete(as(WorkspaceRole.EDITOR), plan.id()).block();
        deletePurchase.run();   // borrado el plan, ya se puede
    }

    @Test
    void solo_se_borra_sin_cuotas_pagadas() {
        InstallmentPlan paid = create("300", 3, null);
        pay(paid, 1, bank, "100", null);
        assertThat(Expect.thrown(ConflictException.class, () -> service.delete(as(WorkspaceRole.EDITOR), paid.id()).block()).code())
                .isEqualTo("PLAN_HAS_PAYMENTS");

        InstallmentPlan fresh = create("300", 3, null);
        service.delete(as(WorkspaceRole.EDITOR), fresh.id()).block();
        assertThat(service.list(as(WorkspaceRole.VIEWER)).map(InstallmentPlan::id).collectList().block()).containsExactly(paid.id());
    }

    @Test
    void exige_editor_para_escribir_y_no_ve_planes_de_otro_espacio() {
        InstallmentPlan plan = create("300", 3, null);
        PayInstallmentCommand c = new PayInstallmentCommand(bank, BigDecimal.TEN, null, null, null);
        Expect.thrown(ForbiddenException.class, () -> service.create(as(WorkspaceRole.VIEWER), command(card, "10", 1, null, false, null)).block());
        Expect.thrown(ForbiddenException.class, () -> service.delete(as(WorkspaceRole.VIEWER), plan.id()).block());
        Expect.thrown(ForbiddenException.class, () -> payments.pay(as(WorkspaceRole.VIEWER), plan.id(), 1, c).block());

        WorkspaceAccess other = new WorkspaceAccess(new WorkspaceId(UUID.randomUUID()), new UserId(UUID.randomUUID()), WorkspaceRole.OWNER);
        assertThat(service.list(other).collectList().block()).isEmpty();
        Expect.thrown(NotFoundException.class, () -> service.get(other, plan.id()).block());
        Expect.thrown(NotFoundException.class, () -> service.delete(other, plan.id()).block());
        Expect.thrown(NotFoundException.class, () -> payments.pay(other, plan.id(), 1, c).block());
    }
}
