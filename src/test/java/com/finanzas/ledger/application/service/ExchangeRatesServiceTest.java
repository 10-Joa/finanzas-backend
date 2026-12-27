package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.support.Expect;
import com.finanzas.ledger.application.port.in.ExchangeRateCommand;
import com.finanzas.ledger.domain.ExchangeRate;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.EntityChangedEvent;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExchangeRatesServiceTest {

    private final LedgerScenario s = new LedgerScenario();

    private ExchangeRateCommand cmd(String from, String to, int day, String rate) {
        return new ExchangeRateCommand(from, to, LocalDate.of(2026, 12, day), new BigDecimal(rate));
    }

    @Test
    void guarda_un_tipo_de_cambio_manual() {
        ExchangeRate r = s.exchangeRates.create(s.editor(), cmd(" usd ", "pen", 4, "3.74")).block();

        assertThat(r.from().getCurrencyCode()).isEqualTo("USD");
        assertThat(r.to().getCurrencyCode()).isEqualTo("PEN");
        assertThat(r.rate()).isEqualByComparingTo("3.74");
        assertThat(r.source()).isEqualTo(ExchangeRate.Source.MANUAL);
        assertThat(s.rates.all()).containsExactly(r);
    }

    @Test
    void repetir_par_y_dia_es_rate_already_exists_pero_otro_dia_u_otro_espacio_si() {
        s.exchangeRates.create(s.editor(), cmd("USD", "PEN", 4, "3.74")).block();
        ConflictException e = Expect.thrown(ConflictException.class, () -> s.exchangeRates.create(s.editor(), cmd("USD", "PEN", 4, "3.80")).block());
        assertThat(e.code()).isEqualTo("RATE_ALREADY_EXISTS");

        assertThat(s.exchangeRates.create(s.editor(), cmd("USD", "PEN", 5, "3.80")).block()).isNotNull();
        assertThat(s.exchangeRates.create(s.access(s.ws2, WorkspaceRole.EDITOR), cmd("USD", "PEN", 4, "3.80")).block()).isNotNull();
        assertThat(s.rates.all()).hasSize(3);
    }

    @Test
    void corregir_el_del_dia_reemplaza_su_valor_y_queda_en_el_historial() {
        ExchangeRate first = s.exchangeRates.set(s.editor(), cmd("USD", "PEN", 4, "3.74")).block();
        s.exchangeRates.create(s.editor(), cmd("USD", "PEN", 3, "3.60")).block();
        s.exchangeRates.create(s.access(s.ws2, WorkspaceRole.EDITOR), cmd("USD", "PEN", 4, "3.50")).block();
        s.changeEvents.published().clear();

        ExchangeRate corrected = s.exchangeRates.set(s.editor(), cmd("USD", "PEN", 4, "3.80")).block();

        assertThat(corrected.id()).isEqualTo(first.id());
        assertThat(s.exchangeRates.list(s.editor(), null, null).collectList().block())
                .extracting(r -> r.rate().stripTrailingZeros().toPlainString()).containsExactly("3.8", "3.6");
        assertThat(s.rates.all()).hasSize(3);
        assertThat(s.changeEvents.published()).singleElement().satisfies(e -> {
            EntityChangedEvent event = (EntityChangedEvent) e;
            assertThat(event.action()).isEqualTo("UPDATE");
            assertThat(event.entityId()).isEqualTo(first.id());
            assertThat(event.changes()).containsOnlyKeys("rate", "from", "to", "date");
        });

        // El de otro día no cuenta como anterior: es uno nuevo
        s.changeEvents.published().clear();
        s.exchangeRates.set(s.editor(), cmd("USD", "PEN", 5, "3.90")).block();
        assertThat(((EntityChangedEvent) s.changeEvents.published().getFirst()).action()).isEqualTo("CREATE");
    }

    @Test
    void corregir_exige_editor_y_datos_validos() {
        assertThat(Expect.thrown(ForbiddenException.class, () -> s.exchangeRates.set(s.viewer(), cmd("USD", "PEN", 4, "3.74")).block()).code())
                .isEqualTo("ROLE_INSUFFICIENT");
        assertThat(Expect.thrown(ValidationException.class, () -> s.exchangeRates.set(s.editor(), cmd("USD", "PEN", 4, "0")).block()).field())
                .isEqualTo("rate");
        assertThat(s.rates.all()).isEmpty();
    }

    @Test
    void datos_invalidos_son_validation_error_con_el_campo() {
        assertThat(Expect.thrown(ValidationException.class, () -> s.exchangeRates.create(s.editor(), cmd("USD", "USD", 4, "1")).block()).field()).isEqualTo("toCurrency");
        assertThat(Expect.thrown(ValidationException.class, () -> s.exchangeRates.create(s.editor(), cmd("USD", "PEN", 4, "0")).block()).field()).isEqualTo("rate");
        assertThat(Expect.thrown(ValidationException.class, () -> s.exchangeRates.create(s.editor(), cmd("DOLAR", "PEN", 4, "3")).block()).field()).isEqualTo("fromCurrency");
        assertThat(Expect.thrown(ValidationException.class, () -> s.exchangeRates.create(s.editor(), cmd(null, "PEN", 4, "3")).block()).field()).isEqualTo("fromCurrency");
        assertThat(Expect.thrown(ValidationException.class, () -> s.exchangeRates.create(s.editor(),
                new ExchangeRateCommand("USD", "PEN", null, BigDecimal.ONE)).block()).field()).isEqualTo("date");
        assertThat(s.rates.all()).isEmpty();
    }

    @Test
    void lista_del_mas_reciente_al_mas_antiguo_con_filtros_por_moneda() {
        s.exchangeRates.create(s.editor(), cmd("USD", "PEN", 1, "3.70")).block();
        s.exchangeRates.create(s.editor(), cmd("USD", "PEN", 5, "3.74")).block();
        s.exchangeRates.create(s.editor(), cmd("EUR", "PEN", 3, "4.10")).block();
        s.exchangeRates.create(s.access(s.ws2, WorkspaceRole.EDITOR), cmd("USD", "PEN", 6, "9.99")).block();

        List<ExchangeRate> all = s.exchangeRates.list(s.viewer(), null, null).collectList().block();
        assertThat(all).extracting(r -> r.date().getDayOfMonth()).containsExactly(5, 3, 1);
        assertThat(s.exchangeRates.list(s.viewer(), "usd", null).collectList().block()).hasSize(2);
        assertThat(s.exchangeRates.list(s.viewer(), null, "PEN").collectList().block()).hasSize(3);
        assertThat(s.exchangeRates.list(s.viewer(), "EUR", "USD").collectList().block()).isEmpty();
        assertThat(Expect.thrown(ValidationException.class, () -> s.exchangeRates.list(s.viewer(), "xx", null).collectList().block()).field()).isEqualTo("from");
    }

    @Test
    void un_visualizador_lista_pero_no_guarda() {
        assertThat(Expect.thrown(ForbiddenException.class, () -> s.exchangeRates.create(s.viewer(), cmd("USD", "PEN", 4, "3.74")).block()).code())
                .isEqualTo("ROLE_INSUFFICIENT");
        assertThat(s.exchangeRates.list(s.viewer(), null, null).collectList().block()).isEmpty();
    }
}
