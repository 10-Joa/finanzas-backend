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
import com.finanzas.installments.application.port.in.MarkInstallmentCommand;
import com.finanzas.installments.application.port.in.PayInstallmentCommand;
import com.finanzas.installments.domain.Installment;
import com.finanzas.installments.domain.InstallmentPlan;
import com.finanzas.installments.domain.InstallmentStatus;
import com.finanzas.installments.domain.PlanStatus;
import com.finanzas.installments.support.FakeInstallmentLedger;
import com.finanzas.installments.support.InMemoryInstallmentPlanRepository;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.RequestLanguage;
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
    private final MarkInstallmentService marks = new MarkInstallmentService(plans, ledger, today, tx, changes);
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
        assertThat(movement(1).note()).isEqualTo("Intereses · Laptop · cuota 1 de 6");
        assertThat(movement(1).categoryId()).isEqualTo(ledger.interestCategory);
        assertThat(ledger.keys.get(1)).isEqualTo("installment-interest:" + paid.paymentTransactionId());
    }

    @Test
    void la_nota_va_en_el_idioma_de_quien_paga() {
        InstallmentPlan plan = create("3400", 6, null);
        payments.pay(as(WorkspaceRole.EDITOR), plan.id(), 2, new PayInstallmentCommand(bank, new BigDecimal("570.10"), null, null, null))
                .contextWrite(c -> RequestLanguage.write(c, "en")).block();
        assertThat(ledger.movements).extracting(NewTransaction::note).containsExactly("Laptop · installment 2 of 6", "Interest · Laptop · installment 2 of 6");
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

    private Installment mark(InstallmentPlan plan, int number, String amount, UUID payment) {
        return marks.mark(as(WorkspaceRole.EDITOR), plan.id(), number,
                new MarkInstallmentCommand(true, amount == null ? null : new BigDecimal(amount), payment)).block();
    }

    private Installment unmark(InstallmentPlan plan, int number) {
        return marks.mark(as(WorkspaceRole.EDITOR), plan.id(), number, new MarkInstallmentCommand(false, null, null)).block();
    }

    private UUID cardPayment(UUID to, String type, String status) {
        return ledger.registerTransaction(as(WorkspaceRole.EDITOR), new NewTransaction(type, TODAY.minusDays(2), new BigDecimal("900"), bank, to,
                null, null, null, null, null, null, status), null).block().id();
    }

    @Test
    void marcar_una_cuota_no_mueve_dinero() {
        InstallmentPlan plan = create("300", 3, null);

        Installment marked = mark(plan, 1, null, null);

        assertThat(marked.status()).isEqualTo(InstallmentStatus.PAID);
        assertThat(marked.actual().amount()).isEqualByComparingTo("100");
        assertThat(marked.paidSeparately()).isFalse();
        assertThat(ledger.movements).isEmpty();
        assertThat(Expect.thrown(ConflictException.class, () -> mark(plan, 1, null, null)).code()).isEqualTo("INSTALLMENT_ALREADY_PAID");

        assertThat(unmark(plan, 1).status()).isEqualTo(InstallmentStatus.PENDING);
        int noted = changeEvents.published().size();
        assertThat(unmark(plan, 1).actual()).isNull();   // repetirlo no es un error, ni otro cambio en el historial
        assertThat(changeEvents.published()).hasSize(noted);
        assertThat(ledger.movements).isEmpty();
        service.delete(as(WorkspaceRole.EDITOR), plan.id()).block();   // sin cuotas pagadas ya se puede borrar
    }

    @Test
    void el_interes_de_una_cuota_marcada_se_carga_a_la_tarjeta_y_se_quita_al_desmarcarla() {
        InstallmentPlan plan = create("300", 3, null);

        Installment marked = mark(plan, 1, "112.50", null);

        assertThat(ledger.movements).hasSize(1);
        assertThat(movement(0).type()).isEqualTo("EXPENSE");
        assertThat(movement(0).accountId()).isEqualTo(card);
        assertThat(movement(0).amount()).isEqualByComparingTo("12.50");
        assertThat(movement(0).note()).isEqualTo("Intereses · Laptop · cuota 1 de 3");
        assertThat(movement(0).categoryId()).isEqualTo(ledger.interestCategory);
        assertThat(movement(0).date()).isEqualTo(TODAY);
        assertThat(hooks.owns(ws, marked.interestTransactionId(), ledger.keys.get(0)).block()).isTrue();

        unmark(plan, 1);
        assertThat(ledger.deletedIds).containsExactly(marked.interestTransactionId());
    }

    @Test
    void borrar_el_pago_de_la_tarjeta_reabre_todas_sus_cuotas_y_quita_sus_intereses() {
        InstallmentPlan phone = create("300", 3, null);
        InstallmentPlan oven = create("200", 2, null);
        UUID payment = cardPayment(card, "TRANSFER", null);
        Installment withInterest = mark(phone, 1, "110", payment);
        mark(oven, 1, null, payment);
        mark(oven, 2, null, null);
        assertThat(movement(1).date()).isEqualTo(TODAY.minusDays(2));   // el interés, el día del pago

        hooks.onTransactionDeleted(as(WorkspaceRole.EDITOR), payment).block();

        assertThat(service.get(as(WorkspaceRole.VIEWER), phone.id()).block().installments()).allMatch(Installment::isPending);
        assertThat(service.get(as(WorkspaceRole.VIEWER), oven.id()).block().installments()).extracting(Installment::isPaid).containsExactly(false, true);
        assertThat(ledger.deletedIds).containsExactly(withInterest.interestTransactionId());
    }

    @Test
    void solo_se_une_a_un_pago_ya_hecho_de_su_tarjeta() {
        InstallmentPlan plan = create("300", 3, null);
        UUID otherCard = ledger.account("PEN", true, false);
        for (UUID wrong : new UUID[]{UUID.randomUUID(), cardPayment(otherCard, "TRANSFER", null), cardPayment(card, "TRANSFER", "PLANNED"),
                cardPayment(null, "EXPENSE", null)}) {
            assertThat(Expect.thrown(ValidationException.class, () -> mark(plan, 1, null, wrong)).field()).isEqualTo("paymentTransactionId");
        }
        assertThat(Expect.thrown(BusinessRuleException.class, () -> mark(plan, 1, "0", null)).code()).isEqualTo("AMOUNT_MUST_BE_POSITIVE");
        assertThat(service.get(as(WorkspaceRole.VIEWER), plan.id()).block().installments()).allMatch(Installment::isPending);
    }

    @Test
    void una_cuota_con_su_propio_pago_se_deshace_borrando_ese_pago() {
        InstallmentPlan plan = create("300", 3, null);
        assertThat(pay(plan, 1, bank, "100", null).paidSeparately()).isTrue();
        assertThat(Expect.thrown(ConflictException.class, () -> unmark(plan, 1)).code()).isEqualTo("INSTALLMENT_PAID_SEPARATELY");
    }

    @Test
    void marcar_exige_editor_y_que_la_cuota_exista() {
        InstallmentPlan plan = create("300", 3, null);
        MarkInstallmentCommand paid = new MarkInstallmentCommand(true, null, null);
        Expect.thrown(ForbiddenException.class, () -> marks.mark(as(WorkspaceRole.VIEWER), plan.id(), 1, paid).block());
        Expect.thrown(NotFoundException.class, () -> mark(plan, 9, null, null));
        Expect.thrown(NotFoundException.class, () -> unmark(plan, 9));
        Expect.thrown(NotFoundException.class, () -> marks.mark(new WorkspaceAccess(new WorkspaceId(UUID.randomUUID()), new UserId(UUID.randomUUID()),
                WorkspaceRole.OWNER), plan.id(), 1, paid).block());
    }

    @Test
    void el_pago_de_una_sola_cuota_no_vale_para_otra() {
        InstallmentPlan plan = create("300", 3, null);
        UUID own = pay(plan, 1, bank, "100", null).paymentTransactionId();
        assertThat(Expect.thrown(ValidationException.class, () -> mark(plan, 2, null, own)).field()).isEqualTo("paymentTransactionId");
    }

    @Test
    void al_borrar_a_mano_el_interes_la_cuota_deja_de_apuntar_a_el() {
        InstallmentPlan plan = create("300", 3, null);
        UUID interest = mark(plan, 1, "112.50", null).interestTransactionId();
        hooks.onTransactionDeleted(as(WorkspaceRole.EDITOR), interest).block();
        assertThat(plans.forgotten).containsExactly(interest);
    }

    @Test
    void la_compra_en_otra_moneda_lleva_el_tipo_de_cambio_escrito() {
        CreatePlanCommand c = command(card, "300", 3, null, true, null);
        service.create(as(WorkspaceRole.EDITOR), new CreatePlanCommand(c.cardAccountId(), c.description(), c.principalAmount(), c.installmentsCount(), null, null,
                c.firstDueDate(), true, category, null, null, new BigDecimal("3.74"))).block();
        assertThat(movement(0).exchangeRate()).isEqualByComparingTo("3.74");
    }
}
