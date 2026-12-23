package com.finanzas.savings.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GoalForecastTest {

    private static final LocalDate TODAY = LocalDate.parse("2026-12-07");
    private static final Currency PEN = Currency.getInstance("PEN");

    /** Falta = target − saved. */
    private static SavingsGoal goal(String target, String saved, String planned, String rate, String date, DatePrecision precision) {
        SavingsGoal g = SavingsGoal.create(new WorkspaceId(UUID.randomUUID()), new GoalDraft("Meta", null, number(target), null,
                date == null ? null : LocalDate.parse(date), precision, number(planned), number(rate), null, null), PEN, Instant.EPOCH);
        return new SavingsGoal(g.id(), g.workspaceId(), g.name(), g.status(), g.manualTarget(), g.currency(), g.targetDate(),
                g.datePrecision(), g.plannedMonthly(), g.expectedReturnRate(), null, 0, g.profile(), null, g.itemsTotal(),
                new BigDecimal(saved), null);
    }

    private static BigDecimal number(String value) {
        return value == null ? null : new BigDecimal(value);
    }

    private static GoalForecast forecast(SavingsGoal goal, String recent) {
        return new GoalForecast(goal, new BigDecimal(recent), TODAY);
    }

    private static SavingsGoal house(String planned, String date) {
        return goal("120000", "8000", planned, null, date, null);
    }

    @Test
    void simula_con_el_ejemplo_del_contrato() {
        GoalProjection p = forecast(house(null, "2031-12-15"), "0").simulate(new BigDecimal("1500"));
        assertThat(p.months()).isEqualTo(75);
        assertThat(p.estimatedDate()).isEqualTo(LocalDate.parse("2033-03-01"));
        assertThat(p.requiredMonthlyForTargetDate()).isEqualByComparingTo("1866.67");
        assertThat(forecast(house(null, null), "0").simulate(new BigDecimal("1500")).requiredMonthlyForTargetDate()).isNull();
        assertThat(forecast(house(null, null), "0").simulate(new BigDecimal("112000")).months()).isEqualTo(1);
    }

    @Test
    void con_rendimiento_se_tarda_menos() {
        SavingsGoal g = goal("120000", "8000", null, "0.05", null, null);
        assertThat(forecast(g, "0").simulate(new BigDecimal("1500")).months()).isEqualTo(66);
        assertThat(forecast(g, "0").terms(null).options().get(3).requiredMonthly()).isEqualByComparingTo("1651.59");
    }

    @Test
    void aportar_lo_que_pide_un_plazo_llega_en_ese_plazo() {
        for (String rate : new String[] {null, "0", "0.0001", "0.05", "0.3", "10"}) {
            GoalForecast f = forecast(goal("120000", "8000", null, rate, null, null), "0");
            for (TermOption option : f.terms(new BigDecimal("0.5")).options()) {
                int months = f.simulate(option.requiredMonthly()).months();
                assertThat(months).isLessThanOrEqualTo(option.years().intValue() * 12);
            }
        }
    }

    @Test
    void opciones_por_plazo() {
        TermOptions t = forecast(house(null, null), "11200.02").terms(new BigDecimal("6.5"));
        assertThat(t.averageMonthly()).isEqualByComparingTo("1866.67");
        assertThat(t.options()).extracting(o -> o.years().intValue()).containsExactly(1, 2, 3, 5, 7, 10, 15);
        assertThat(t.options()).extracting(TermOption::reachable).containsExactly(false, false, false, true, true, true, true);
        assertThat(t.options().get(3).requiredMonthly()).isEqualByComparingTo("1866.67");
        assertThat(t.custom().requiredMonthly()).isEqualByComparingTo("1435.90");
        assertThat(forecast(house(null, null), "0").terms(null).custom()).isNull();
    }

    @Test
    void el_avance_usa_lo_planificado_o_el_promedio() {
        GoalProgress planned = forecast(house("1500", null), "7600").progress();
        assertThat(planned.averageMonthly()).isEqualByComparingTo("1266.67");
        assertThat(planned.monthsToGoal()).isEqualTo(75);
        assertThat(planned.requiredMonthly()).isNull();
        assertThat(planned.onTrack()).isNull();
        assertThat(forecast(house(null, null), "7600").progress().monthsToGoal()).isEqualTo(89);
        GoalProgress still = forecast(house(null, null), "-600").progress();
        assertThat(still.averageMonthly()).isEqualByComparingTo("-100");
        assertThat(still.monthsToGoal()).isNull();
        assertThat(still.estimatedDate()).isNull();
    }

    @Test
    void va_a_tiempo_si_el_promedio_real_alcanza() {
        assertThat(forecast(house("5000", "2031-12-15"), "11200.02").progress().onTrack()).isTrue();
        assertThat(forecast(house("5000", "2031-12-15"), "11199").progress().onTrack()).isFalse();
    }

    @Test
    void con_la_fecha_encima_o_pasada_hace_falta_todo() {
        GoalProgress thisMonth = forecast(goal("100", "0", null, null, "2026-12-01", DatePrecision.MONTH), "600").progress();
        assertThat(thisMonth.requiredMonthly()).isEqualByComparingTo("100");
        assertThat(thisMonth.onTrack()).isTrue();
        assertThat(forecast(goal("100", "0", null, null, "2026-12-07", DatePrecision.DAY), "600").progress().onTrack()).isTrue();
        assertThat(forecast(goal("100", "0", null, null, "2026-12-06", DatePrecision.DAY), "600").progress().onTrack()).isFalse();
        assertThat(forecast(goal("100", "0", null, null, "2026-11-01", DatePrecision.MONTH), "600").progress().onTrack()).isFalse();
    }

    @Test
    void una_meta_cumplida_no_necesita_mas() {
        GoalProgress p = forecast(goal("100", "130", null, null, "2026-01-01", DatePrecision.DAY), "-60").progress();
        assertThat(p.monthsToGoal()).isZero();
        assertThat(p.estimatedDate()).isEqualTo(LocalDate.parse("2026-12-01"));
        assertThat(p.requiredMonthly()).isEqualByComparingTo("0");
        assertThat(p.onTrack()).isTrue();
        assertThat(forecast(goal("100", "130", null, "0.05", null, null), "0").terms(null).options()).allMatch(TermOption::reachable);
    }

    @Test
    void sin_monto_no_hay_proyeccion() {
        GoalForecast idea = forecast(goal(null, "50", "10", null, "2027-01-01", null), "50");
        GoalProgress p = idea.progress();
        assertThat(p.saved()).isEqualByComparingTo("50");
        assertThat(p.averageMonthly()).isEqualByComparingTo("8.33");
        assertThat(p.remaining()).isNull();
        assertThat(p.monthsToGoal()).isNull();
        assertThat(p.requiredMonthly()).isNull();
        assertThat(p.onTrack()).isNull();
        assertThat(Expect.thrown(BusinessRuleException.class, () -> idea.simulate(BigDecimal.TEN)).code()).isEqualTo("GOAL_NO_TARGET");
        assertThat(Expect.thrown(BusinessRuleException.class, () -> idea.terms(null)).code()).isEqualTo("GOAL_NO_TARGET");
    }

    @Test
    void valores_extremos() {
        for (String rate : new String[] {null, "0.05"}) {
            GoalForecast f = forecast(goal("999999999999.99", "0", null, rate, null, null), "0");
            assertThat(f.simulate(new BigDecimal("0.01")).months()).isNull();
            assertThat(f.simulate(new BigDecimal("0.01")).estimatedDate()).isNull();
        }
        assertThat(forecast(goal("12", "0", null, null, null, null), "0").simulate(new BigDecimal("0.01")).months()).isEqualTo(1200);
        GoalForecast f = forecast(house(null, null), "0");
        for (String bad : new String[] {"0", "-5", "0.009", "1E-999999999", "1E+999999999"}) {
            assertThat(Expect.thrown(ValidationException.class, () -> f.simulate(new BigDecimal(bad))).field()).isEqualTo("monthly");
        }
        for (String bad : new String[] {"0", "0.09", "101", "1E+999999999"}) {
            assertThat(Expect.thrown(ValidationException.class, () -> f.terms(new BigDecimal(bad))).field()).isEqualTo("years");
        }
    }

    @Test
    void el_promedio_mira_el_mes_en_curso_y_los_cinco_anteriores() {
        assertThat(GoalForecast.averageSince(TODAY)).isEqualTo(LocalDate.parse("2026-07-01"));
    }
}
