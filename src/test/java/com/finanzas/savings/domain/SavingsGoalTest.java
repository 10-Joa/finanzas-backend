package com.finanzas.savings.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SavingsGoalTest {

    private static final Currency PEN = Currency.getInstance("PEN");
    private static final Instant NOW = Instant.parse("2026-12-07T15:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-12-07");

    private static GoalDraft draft(String target, GoalStatus status) {
        return new GoalDraft("Viaje", status, target == null ? null : new BigDecimal(target), null, null, null, null, null, null, null);
    }

    private static SavingsGoal goal(String target) {
        return SavingsGoal.create(new WorkspaceId(UUID.randomUUID()), draft(target, null), PEN, NOW);
    }

    private static SavingsGoal with(SavingsGoal g, String items, String saved) {
        return new SavingsGoal(g.id(), g.workspaceId(), g.name(), g.status(), g.manualTarget(), g.currency(), g.targetDate(),
                g.datePrecision(), g.plannedMonthly(), g.expectedReturnRate(), g.linkedAccountId(), g.priority(), g.profile(),
                g.achievedAt(), new BigDecimal(items), new BigDecimal(saved), null);
    }

    private static String invalid(GoalDraft draft) {
        return Expect.thrown(ValidationException.class, () -> goal(null).revise(draft, NOW)).field();
    }

    @Test
    void avance_con_el_ejemplo_del_contrato() {
        SavingsGoal g = with(goal("120000"), "0", "8000");
        assertThat(g.remaining()).isEqualByComparingTo("112000");
        assertThat(g.progressPct()).isEqualByComparingTo("6.7");
        SavingsGoal over = with(goal("100"), "0", "130");
        assertThat(over.remaining()).isEqualByComparingTo("0");
        assertThat(over.progressPct()).isEqualByComparingTo("130");
        SavingsGoal idea = goal(null);
        assertThat(idea.status()).isEqualTo(GoalStatus.IDEA);
        assertThat(idea.currency()).isEqualTo(PEN);
        assertThat(idea.target()).isNull();
        assertThat(idea.remaining()).isNull();
        assertThat(idea.progressPct()).isNull();
    }

    @Test
    void con_rubros_el_objetivo_es_su_suma_y_editar_no_pisa_el_manual() {
        SavingsGoal g = with(goal("3000"), "1800", "0");
        assertThat(g.target()).isEqualByComparingTo("1800");
        SavingsGoal edited = g.revise(draft("1800", null), NOW);
        assertThat(edited.manualTarget()).isEqualByComparingTo("3000");
        assertThat(goal("3000").revise(draft(null, null), NOW).target()).isNull();
    }

    @Test
    void guarda_cuando_se_logro_y_lo_quita_si_se_reabre() {
        SavingsGoal done = goal("10").revise(draft("10", GoalStatus.ACHIEVED), NOW);
        assertThat(done.achievedAt()).isEqualTo(NOW);
        assertThat(done.revise(draft("10", null), NOW.plusSeconds(60)).achievedAt()).isEqualTo(NOW);
        assertThat(done.revise(draft("10", GoalStatus.ACTIVE), NOW).achievedAt()).isNull();
    }

    @Test
    void la_fecha_de_mes_queda_en_el_dia_uno() {
        LocalDate day = LocalDate.parse("2027-07-18");
        GoalDraft month = new GoalDraft("Viaje", null, null, null, day, DatePrecision.MONTH, null, null, null, 2);
        SavingsGoal g = goal(null).revise(month, NOW);
        assertThat(g.targetDate()).isEqualTo(LocalDate.parse("2027-07-01"));
        assertThat(g.priority()).isEqualTo(2);
        assertThat(goal(null).revise(new GoalDraft("Viaje", null, null, null, day, null, null, null, null, null), NOW).datePrecision()).isEqualTo(DatePrecision.DAY);
        assertThat(g.revise(new GoalDraft("Viaje", null, null, null, null, DatePrecision.MONTH, null, null, null, null), NOW).datePrecision()).isNull();
        assertThat(g.revise(draft(null, null), NOW).priority()).isEqualTo(2);
    }

    @Test
    void valida_los_datos() {
        assertThat(invalid(new GoalDraft(" ", null, null, null, null, null, null, null, null, null))).isEqualTo("name");
        assertThat(invalid(draft("0", null))).isEqualTo("targetAmount");
        assertThat(invalid(draft("-5", null))).isEqualTo("targetAmount");
        assertThat(invalid(new GoalDraft("V", null, null, null, null, null, BigDecimal.ZERO, null, null, null))).isEqualTo("plannedMonthly");
        assertThat(invalid(new GoalDraft("V", null, null, null, null, null, null, new BigDecimal("-0.1"), null, null))).isEqualTo("expectedReturnRate");
        assertThat(invalid(new GoalDraft("V", null, null, null, null, null, null, new BigDecimal("12"), null, null))).isEqualTo("expectedReturnRate");
        assertThat(invalid(new GoalDraft("V", null, null, null, null, null, null, null, null, -1))).isEqualTo("priority");
        assertThat(Expect.thrown(ValidationException.class, () -> GoalItem.create(goal(null), "Pasajes", new BigDecimal("-1"), null)).field()).isEqualTo("amount");
        assertThat(Expect.thrown(ValidationException.class, () -> GoalProfile.of(null, null, "x".repeat(301), null)).field()).isEqualTo("motivationQuote");
    }

    @Test
    void un_retiro_no_pasa_de_lo_ahorrado() {
        SavingsGoal g = with(goal("100"), "0", "50");
        UserId user = new UserId(UUID.randomUUID());
        Contribution all = Contribution.create(UUID.randomUUID(), g, TODAY, new BigDecimal("-50"), null, user, TODAY);
        assertThat(all.isWithdrawal()).isTrue();
        assertThat(all.corrected(TODAY, new BigDecimal("40")).amount()).isEqualByComparingTo("-40");
        assertThat(Expect.thrown(ValidationException.class, () -> Contribution.create(UUID.randomUUID(), g, TODAY, new BigDecimal("-50.01"), null, user, TODAY)).field()).isEqualTo("amount");
        assertThat(Expect.thrown(BusinessRuleException.class, () -> Contribution.create(UUID.randomUUID(), g, TODAY, new BigDecimal("0.00"), null, user, TODAY)).code()).isEqualTo("AMOUNT_MUST_BE_POSITIVE");
        assertThat(Expect.thrown(ValidationException.class, () -> Contribution.create(UUID.randomUUID(), g, TODAY.plusDays(1), BigDecimal.ONE, null, user, TODAY)).field()).isEqualTo("date");
    }
}
