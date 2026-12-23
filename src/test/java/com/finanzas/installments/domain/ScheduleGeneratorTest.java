package com.finanzas.installments.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ScheduleGeneratorTest {

    private static List<ScheduleGenerator.Share> generate(String principal, int count, String rate) {
        return ScheduleGenerator.generate(Money.of(principal, "PEN"), count, rate == null ? null : new BigDecimal(rate));
    }

    private static List<String> totals(List<ScheduleGenerator.Share> shares) {
        return shares.stream().map(s -> s.total().amount().toPlainString()).toList();
    }

    private static Money principal(List<ScheduleGenerator.Share> shares) {
        return shares.stream().map(ScheduleGenerator.Share::principal).reduce(Money::plus).orElseThrow();
    }

    @Test
    void sin_interes_la_ultima_absorbe_el_resto() {
        assertThat(totals(generate("3400", 6, null))).containsExactly("566.67", "566.67", "566.67", "566.67", "566.67", "566.65");
        assertThat(totals(generate("100", 1, null))).containsExactly("100.00");
        assertThat(totals(generate("90", 3, "0"))).containsExactly("30.00", "30.00", "30.00");
    }

    /** 1000 al 24 % anual en 3 meses: i = 1.24^(1/12) − 1 = 1.808758 %, cuota = 345.46. */
    @Test
    void con_interes_la_cuota_es_fija_y_el_capital_crece() {
        List<ScheduleGenerator.Share> shares = generate("1000", 3, "0.24");
        assertThat(totals(shares).subList(0, 2)).containsExactly("345.46", "345.46");
        assertThat(shares.get(2).total().amount()).isBetween(new BigDecimal("345.40"), new BigDecimal("345.52"));
        assertThat(shares.get(0).principal().amount()).isEqualByComparingTo("327.37");
        assertThat(principal(shares)).isEqualTo(Money.of("1000", "PEN"));
    }

    @Test
    void el_capital_de_las_cuotas_siempre_suma_el_del_plan() {
        Random random = new Random(7);
        for (int k = 0; k < 2000; k++) {
            Money principal = new Money(BigDecimal.valueOf(1000 + random.nextInt(5_000_000), 2), Currency.getInstance("PEN"));
            int count = 1 + random.nextInt(48);
            BigDecimal rate = random.nextBoolean() ? null : BigDecimal.valueOf(1 + random.nextInt(9999), 4);
            List<ScheduleGenerator.Share> shares;
            try {
                shares = ScheduleGenerator.generate(principal, count, rate);
            } catch (ValidationException tooMany) {
                continue;
            }
            assertThat(principal(shares)).as("%s en %s al %s", principal, count, rate).isEqualTo(principal);
            assertThat(shares).allMatch(s -> s.principal().isPositive() && s.total().amount().compareTo(s.principal().amount()) >= 0);
        }
    }

    @Test
    void rechaza_tantas_cuotas_que_alguna_quedaria_en_cero_o_negativa() {
        assertThat(Expect.thrown(ValidationException.class, () -> generate("1", 60, null)).field()).isEqualTo("installmentsCount");
        assertThat(Expect.thrown(ValidationException.class, () -> generate("0.10", 12, "0.5")).field()).isEqualTo("installmentsCount");
    }

    @Test
    void respeta_los_decimales_de_la_moneda() {
        List<ScheduleGenerator.Share> yen = ScheduleGenerator.generate(Money.of("1000", "JPY"), 3, null);
        assertThat(totals(yen)).containsExactly("333", "333", "334");
    }
}
