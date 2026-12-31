package com.finanzas.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.BusinessRuleException;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class TransactionFilterTest {

    @Test
    void un_rango_al_reves_es_invalid_range() {
        assertThat(Expect.thrown(BusinessRuleException.class,
                () -> new TransactionFilter(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1), null, null, null, null, null, null)).code())
                .isEqualTo("INVALID_RANGE");
    }

    @Test
    void los_extremos_pueden_faltar_o_coincidir() {
        assertThat(new TransactionFilter(LocalDate.of(2026, 12, 10), null, null, null, null, null, null, null).to()).isNull();
        assertThat(new TransactionFilter(null, LocalDate.of(2026, 12, 10), null, null, null, null, null, null).from()).isNull();
        assertThat(new TransactionFilter(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 10), null, null, null, null, null, null)).isNotNull();
        assertThat(TransactionFilter.none().type()).isNull();
    }
}
