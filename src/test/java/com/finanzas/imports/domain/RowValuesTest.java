package com.finanzas.imports.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.ValidationException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class RowValuesTest {

    private static RowValues row(String... pairs) {
        Map<String, String> data = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            data.put(pairs[i], pairs[i + 1]);
        }
        return new RowValues(data);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"36|36", "36.5|36.5", "36,5|36.5", "1234.50|1234.50", "1,234.50|1234.50", "1.234,50|1234.50", "1,234|1234",
            "1.234.567|1234567", "S/ 36.50|36.50", "S/. 1,200.00|1200", "US$ 20|20", "$ 5|5", "PEN 7|7", "1 200.50|1200.50"})
    void entiende_las_formas_habituales_de_escribir_un_monto(String text, String expected) {
        assertThat(row("type", "Egreso", "amount", text).amount()).isEqualByComparingTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.234", "12abc", "1,23,4", "--5", "1e5", "=1+1", "NaN"})
    void rechaza_lo_ambiguo_o_mal_escrito(String text) {
        assertThat(Expect.thrown(ValidationException.class, () -> row("amount", text).amount()).field()).isEqualTo("amount");
    }

    @Test
    void en_un_tipo_de_cambio_tres_cifras_son_decimales() {
        assertThat(row("exchangeRate", "3.745").number(ImportColumn.EXCHANGE_RATE)).isEqualByComparingTo("3.745");
        assertThat(row("exchangeRate", "3,745").number(ImportColumn.EXCHANGE_RATE)).isEqualByComparingTo("3.745");
        assertThat(row().number(ImportColumn.EXCHANGE_RATE)).isNull();
    }

    @Test
    void sin_columna_de_tipo_decide_el_signo_y_con_ella_el_signo_se_conserva() {
        assertThat(row("amount", "-36").type()).isEqualTo("EXPENSE");
        assertThat(row("amount", "-36").amount()).isEqualByComparingTo("36");
        assertThat(row("amount", "36").type()).isEqualTo("INCOME");
        assertThat(row("amount", "-36", "type", "Egreso").amount()).isEqualByComparingTo("-36");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-12-07", "7/12/2026", "07/12/2026", "07-12-2026"})
    void lee_la_fecha(String text) {
        assertThat(row("date", text).date()).isEqualTo("2026-12-07");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-02-30", "12/31/2026", "ayer", "46000", ""})
    void rechaza_una_fecha_que_no_existe(String text) {
        Expect.thrown(ValidationException.class, () -> row("date", text).date());
    }

    @Test
    void convierte_la_fecha_numerica_de_excel() {
        assertThat(RowValues.fromExcelDate("46363")).isEqualTo("2026-12-07");
        assertThat(RowValues.fromExcelDate("2026-12-07")).isEqualTo("2026-12-07");
    }

    @Test
    void lee_tipo_estado_y_textos_protegidos() {
        assertThat(row("type", " TRANSFERENCIA ").type()).isEqualTo("TRANSFER");
        assertThat(row("status", "Pendiente").status()).isEqualTo("PLANNED");
        assertThat(row("status", "Pending").status()).isEqualTo("PLANNED");
        assertThat(row().status()).isEqualTo("POSTED");
        Expect.thrown(ValidationException.class, () -> row("type", "Otro").type());
        Expect.thrown(ValidationException.class, () -> row("status", "Otro").status());
        assertThat(row("note", "'=1+1").text(ImportColumn.NOTE)).isEqualTo("=1+1");
        assertThat(row("note", "'hola").text(ImportColumn.NOTE)).isEqualTo("'hola");
    }

    @Test
    void reconoce_las_columnas_en_cualquier_orden_y_dice_cual_falta() {
        assertThat(ImportColumn.locate(List.of("Monto", "otra cosa", " FECHA ", "Cuenta", "Categoría")))
                .isEqualTo(Map.of(0, ImportColumn.AMOUNT, 2, ImportColumn.DATE, 3, ImportColumn.ACCOUNT, 4, ImportColumn.CATEGORY));
        assertThat(Expect.thrown(ValidationException.class, () -> ImportColumn.locate(List.of("fecha", "nota"))).getMessage())
                .contains("«monto»").contains("«cuenta»").doesNotContain("«fecha»");
        Expect.thrown(ValidationException.class, () -> ImportColumn.locate(List.of("fecha", "monto", "cuenta", "importe")));
    }
}
