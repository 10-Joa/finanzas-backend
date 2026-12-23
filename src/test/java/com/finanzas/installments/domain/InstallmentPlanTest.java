package com.finanzas.installments.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InstallmentPlanTest {

    private static InstallmentPlan plan(String description, String amount, Integer count, InterestType type, String rate, String due) {
        return InstallmentPlan.create(new WorkspaceId(UUID.randomUUID()), new PlanDraft(UUID.randomUUID(), description,
                Money.of(amount, "PEN"), count, type, rate == null ? null : new BigDecimal(rate),
                due == null ? null : LocalDate.parse(due), null));
    }

    private static InstallmentPlan withEstimate(String estimate, InterestType type) {
        return InstallmentPlan.create(new WorkspaceId(UUID.randomUUID()), new PlanDraft(UUID.randomUUID(), "Laptop",
                Money.of("3400", "PEN"), 6, type, type == InterestType.RATE ? new BigDecimal("0.24") : null,
                LocalDate.parse("2027-01-15"), Money.of(estimate, "PEN")));
    }

    private static InstallmentPlan laptop() {
        return plan("Laptop", "300", 3, InterestType.NONE, null, "2027-01-31");
    }

    private static String invalid(String description, Integer count, InterestType type, String rate, String due) {
        return Expect.thrown(ValidationException.class, () -> plan(description, "300", count, type, rate, due)).field();
    }

    @Test
    void la_cuota_aproximada_del_banco_es_lo_estimado_y_no_cambia_el_capital() {
        InstallmentPlan plan = withEstimate("603", InterestType.NONE);
        assertThat(plan.installments()).allMatch(i -> i.estimated().equals(Money.of("603", "PEN")));
        assertThat(plan.pendingPrincipal()).isEqualTo(Money.of("3400", "PEN"));
        assertThat(plan.installments().get(0).toCard(Money.of("610", "PEN"))).isEqualTo(Money.of("566.67", "PEN"));
    }

    @Test
    void la_cuota_aproximada_cubre_el_capital_y_no_se_mezcla_con_la_tasa() {
        assertThat(withEstimate("566.66", InterestType.NONE).installments()).hasSize(6);
        assertThat(Expect.thrown(ValidationException.class, () -> withEstimate("566.65", InterestType.NONE)).field()).isEqualTo("estimatedInstallment");
        assertThat(Expect.thrown(ValidationException.class, () -> withEstimate("603", InterestType.RATE)).field()).isEqualTo("estimatedInstallment");
    }

    @Test
    void vence_el_mismo_dia_de_cada_mes_o_el_ultimo() {
        assertThat(laptop().installments()).extracting(Installment::dueDate).containsExactly(LocalDate.parse("2027-01-31"),
                LocalDate.parse("2027-02-28"), LocalDate.parse("2027-03-31"));
    }

    @Test
    void valida_los_datos() {
        assertThat(invalid(" ", 3, InterestType.NONE, null, "2027-01-15")).isEqualTo("description");
        assertThat(invalid("x".repeat(121), 3, InterestType.NONE, null, "2027-01-15")).isEqualTo("description");
        assertThat(invalid("Laptop", null, InterestType.NONE, null, "2027-01-15")).isEqualTo("installmentsCount");
        assertThat(invalid("Laptop", 0, InterestType.NONE, null, "2027-01-15")).isEqualTo("installmentsCount");
        assertThat(invalid("Laptop", 121, InterestType.NONE, null, "2027-01-15")).isEqualTo("installmentsCount");
        assertThat(invalid("Laptop", 3, InterestType.NONE, null, null)).isEqualTo("firstDueDate");
        assertThat(invalid("Laptop", 3, InterestType.NONE, null, "9999-12-31")).isEqualTo("firstDueDate");
        assertThat(invalid("Laptop", 3, InterestType.RATE, null, "2027-01-15")).isEqualTo("annualRate");
        assertThat(invalid("Laptop", 3, InterestType.RATE, "-0.1", "2027-01-15")).isEqualTo("annualRate");
        assertThat(invalid("Laptop", 3, InterestType.RATE, "24", "2027-01-15")).isEqualTo("annualRate");
        assertThat(invalid("Laptop", 3, InterestType.NONE, "0.24", "2027-01-15")).isEqualTo("annualRate");
        assertThat(Expect.thrown(BusinessRuleException.class, () -> plan("Laptop", "0", 3, InterestType.NONE, null, "2027-01-15")).code())
                .isEqualTo("AMOUNT_MUST_BE_POSITIVE");
    }

    @Test
    void al_pagar_baja_el_capital_pendiente_y_con_la_ultima_termina() {
        Money hundred = Money.of("100", "PEN");
        InstallmentPlan plan = laptop().pay(2, Money.of("105", "PEN"), UUID.randomUUID());
        assertThat(plan.pendingPrincipal()).isEqualTo(Money.of("200", "PEN"));
        assertThat(plan.status()).isEqualTo(PlanStatus.ACTIVE);
        assertThat(plan.pay(1, hundred, UUID.randomUUID()).pay(3, hundred, UUID.randomUUID()).status()).isEqualTo(PlanStatus.DONE);
    }

    @Test
    void no_se_paga_dos_veces_ni_se_borra_con_pagos() {
        InstallmentPlan plan = laptop();
        plan.requireDeletable();
        InstallmentPlan paid = plan.pay(1, Money.of("100", "PEN"), UUID.randomUUID());
        assertThat(Expect.thrown(ConflictException.class, () -> paid.payable(1)).code()).isEqualTo("INSTALLMENT_ALREADY_PAID");
        assertThat(Expect.thrown(ConflictException.class, paid::requireDeletable).code()).isEqualTo("PLAN_HAS_PAYMENTS");
        Expect.thrown(NotFoundException.class, () -> paid.payable(4));
    }
}
