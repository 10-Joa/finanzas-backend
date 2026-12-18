package com.finanzas.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.ValidationException;
import org.junit.jupiter.api.Test;

class StatementPeriodTest {

    @Test
    void interpreta_yyyy_mm_y_lo_devuelve_igual() {
        assertThat(StatementPeriod.parse("2026-12").toString()).isEqualTo("2026-12");
        assertThat(StatementPeriod.parse(" 2027-01 ").value().getMonthValue()).isEqualTo(1);
    }

    @Test
    void rechaza_lo_que_no_es_un_mes_valido() {
        for (String bad : new String[] {null, "", "2026-13", "2026-00", "2026-1", "26-12", "2026/12", "2026-12-01", "abcd-ef", "1999-12", "2101-01"}) {
            assertThat(Expect.thrown(ValidationException.class, () -> StatementPeriod.parse(bad)).field()).as(String.valueOf(bad)).isEqualTo("period");
        }
    }
}
