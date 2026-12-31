package com.finanzas.recurring.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RecurringRuleTest {

    private static final LocalDate TODAY = LocalDate.parse("2026-12-22");
    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final UUID account = UUID.randomUUID();
    private final UUID category = UUID.randomUUID();

    private RuleDraft draft(String name, String amount, Integer day, String start, String end, boolean active) {
        return new RuleDraft(name, RuleType.EXPENSE, amount == null ? null : new BigDecimal(amount), false, account, category, day, null,
                start == null ? null : LocalDate.parse(start), end == null ? null : LocalDate.parse(end), active);
    }

    private RuleDraft on(int day, String start, String end, boolean active) {
        return draft("Gimnasio", "50", day, start, end, active);
    }

    private RecurringRule create(RuleDraft draft) {
        return RecurringRule.create(ws, draft, TODAY);
    }

    private String invalid(RuleDraft draft) {
        return Expect.thrown(ValidationException.class, () -> create(draft)).field();
    }

    @Test
    void una_regla_nueva_empieza_en_el_mes_en_curso_aunque_su_inicio_sea_antiguo() {
        assertThat(create(on(5, "2020-01-01", null, true)).nextRun()).isEqualTo("2026-12-05");
        assertThat(create(on(28, "2020-01-01", null, true)).nextRun()).isEqualTo("2026-12-28");
        assertThat(create(on(5, "2026-12-10", null, true)).nextRun()).isEqualTo("2027-01-05");
    }

    @Test
    void valida_los_datos() {
        assertThat(invalid(draft(" ", "50", 5, "2026-12-01", null, true))).isEqualTo("name");
        assertThat(invalid(draft("x".repeat(81), "50", 5, "2026-12-01", null, true))).isEqualTo("name");
        assertThat(invalid(draft("Luz", null, 5, "2026-12-01", null, true))).isEqualTo("amount");
        assertThat(invalid(draft("Luz", "50", null, "2026-12-01", null, true))).isEqualTo("dayOfMonth");
        assertThat(invalid(on(0, "2026-12-01", null, true))).isEqualTo("dayOfMonth");
        assertThat(invalid(on(32, "2026-12-01", null, true))).isEqualTo("dayOfMonth");
        assertThat(invalid(on(5, null, null, true))).isEqualTo("startDate");
        assertThat(invalid(on(5, "0001-01-01", null, true))).isEqualTo("startDate");
        assertThat(invalid(on(5, "2026-12-01", "9999-12-31", true))).isEqualTo("endDate");
        assertThat(invalid(on(5, "2026-12-02", "2026-12-01", true))).isEqualTo("endDate");
        assertThat(create(on(1, "2026-12-01", "2026-12-01", true)).nextRun()).isEqualTo("2026-12-01");
        assertThat(Expect.thrown(BusinessRuleException.class, () -> create(draft("Luz", "0", 5, "2026-12-01", null, true))).code())
                .isEqualTo("AMOUNT_MUST_BE_POSITIVE");
    }

    @Test
    void en_pausa_o_terminada_no_tiene_proxima_fecha() {
        assertThat(create(on(5, "2026-12-01", null, false)).nextRun()).isNull();
        RecurringRule last = create(on(5, "2026-12-01", "2026-12-31", true));
        assertThat(last.nextRun()).isEqualTo("2026-12-05");
        assertThat(last.advanced().nextRun()).isNull();
        assertThat(last.advanced().isDue(LocalDate.parse("2027-02-01"))).isFalse();
    }

    @Test
    void toca_desde_su_fecha_inclusive() {
        RecurringRule rule = create(on(22, "2026-12-01", null, true));
        assertThat(rule.isDue(TODAY)).isTrue();
        assertThat(rule.isDue(TODAY.minusDays(1))).isFalse();
    }

    @Test
    void al_avanzar_recupera_el_dia_pedido_despues_de_un_mes_corto() {
        RecurringRule january = RecurringRule.create(ws, on(31, "2027-01-01", null, true), LocalDate.parse("2027-01-01"));
        assertThat(january.advanced().nextRun()).isEqualTo("2027-02-28");
        assertThat(january.advanced().advanced().nextRun()).isEqualTo("2027-03-31");
        assertThat(january.idempotencyKey()).isEqualTo("rule:" + january.id() + ":2027-01");
    }

    @Test
    void editar_el_monto_no_mueve_la_proxima_fecha_ni_pierde_meses_atrasados() {
        RecurringRule october = RecurringRule.create(ws, on(5, "2026-10-01", null, true), LocalDate.parse("2026-10-01"));
        RecurringRule revised = october.revise(draft("Gym", "60", 5, "2026-10-01", null, true), TODAY);
        assertThat(revised.id()).isEqualTo(october.id());
        assertThat(revised.amount()).isEqualByComparingTo("60");
        assertThat(revised.nextRun()).isEqualTo("2026-10-05");

        RecurringRule done = create(on(5, "2026-12-01", null, true)).advanced();
        assertThat(done.revise(draft("Gym", "60", 5, "2026-12-01", null, true), TODAY).nextRun()).isEqualTo("2027-01-05");
    }

    @Test
    void al_reactivarla_sigue_desde_el_mes_en_curso() {
        RecurringRule paused = RecurringRule.create(ws, on(5, "2026-06-01", null, false), LocalDate.parse("2026-06-01"));
        assertThat(paused.revise(on(5, "2026-06-01", null, true), TODAY).nextRun()).isEqualTo("2026-12-05");

        RecurringRule ended = RecurringRule.create(ws, on(5, "2026-06-01", "2026-07-31", true), LocalDate.parse("2026-06-01"))
                .advanced().advanced();
        assertThat(ended.nextRun()).isNull();
        assertThat(ended.revise(on(5, "2026-06-01", null, true), TODAY).nextRun()).isEqualTo("2026-12-05");
    }

    @Test
    void si_el_mes_en_curso_ya_se_genero_la_proxima_fecha_es_la_del_siguiente() {
        RecurringRule generated = create(on(5, "2026-12-01", null, true)).advanced();
        assertThat(generated.revise(on(28, "2026-12-01", null, true), TODAY).nextRun()).isEqualTo("2027-01-28");

        RecurringRule paused = generated.revise(on(5, "2026-12-01", null, false), TODAY);
        assertThat(paused.nextRun()).isNull();
        assertThat(paused.revise(on(5, "2026-12-01", null, true), TODAY).nextRun()).isEqualTo("2027-01-05");
    }

    @Test
    void corregir_un_inicio_equivocado_vuelve_al_mes_en_curso() {
        RecurringRule wrong = create(on(5, "2027-12-01", null, true));
        assertThat(wrong.nextRun()).isEqualTo("2027-12-05");
        assertThat(wrong.revise(on(5, "2026-12-01", null, true), TODAY).nextRun()).isEqualTo("2026-12-05");
    }

    private RuleDraft weekly(DayOfWeek day, String start, boolean active) {
        return new RuleDraft("Medicinas", RuleType.EXPENSE, new BigDecimal("400"), false, account, category, null, day,
                LocalDate.parse(start), null, active);
    }

    /** Hoy es martes 22 de diciembre de 2026. */
    @Test
    void una_semanal_empieza_como_pronto_en_la_semana_en_curso_y_avanza_por_semanas() {
        RecurringRule rule = create(weekly(DayOfWeek.MONDAY, "2020-01-01", true));
        assertThat(rule.nextRun()).isEqualTo("2026-12-21");
        assertThat(rule.advanced().nextRun()).isEqualTo("2026-12-28");
        assertThat(rule.advanced().idempotencyKey()).isEqualTo("rule:" + rule.id() + ":2026-W53");
        assertThat(create(weekly(DayOfWeek.MONDAY, "2026-12-22", true)).nextRun()).isEqualTo("2026-12-28");
    }

    @Test
    void cambiar_el_dia_no_repite_la_semana_ya_generada() {
        RecurringRule done = create(weekly(DayOfWeek.MONDAY, "2026-12-01", true)).advanced();
        assertThat(done.revise(weekly(DayOfWeek.THURSDAY, "2026-12-01", true), TODAY).nextRun()).isEqualTo("2026-12-31");
        RecurringRule pending = create(weekly(DayOfWeek.FRIDAY, "2026-12-01", true));
        assertThat(pending.revise(weekly(DayOfWeek.WEDNESDAY, "2026-12-01", true), TODAY).nextRun()).isEqualTo("2026-12-23");
    }

    @Test
    void una_semanal_en_pausa_no_recupera_las_semanas_pasadas() {
        RecurringRule paused = RecurringRule.create(ws, weekly(DayOfWeek.FRIDAY, "2026-06-01", false), LocalDate.parse("2026-06-01"));
        assertThat(paused.revise(weekly(DayOfWeek.FRIDAY, "2026-06-01", true), TODAY).nextRun()).isEqualTo("2026-12-25");
    }

    @Test
    void pasar_de_mensual_a_semanal_o_al_reves_no_anota_lo_que_ya_paso() {
        RecurringRule monthly = create(on(28, "2026-12-01", null, true));
        assertThat(monthly.revise(weekly(DayOfWeek.MONDAY, "2026-12-01", true), TODAY).nextRun()).isEqualTo("2026-12-28");
        // Diciembre ya se anotó entero: las semanas empiezan en enero
        assertThat(monthly.advanced().revise(weekly(DayOfWeek.MONDAY, "2026-12-01", true), TODAY).nextRun()).isEqualTo("2027-01-04");
        RecurringRule weekly = create(weekly(DayOfWeek.MONDAY, "2026-12-01", true)).advanced();
        assertThat(weekly.revise(on(5, "2026-12-01", null, true), TODAY).nextRun()).isEqualTo("2027-01-05");
        assertThat(weekly.revise(on(30, "2026-12-01", null, true), TODAY).nextRun()).isEqualTo("2026-12-30");
    }
}
