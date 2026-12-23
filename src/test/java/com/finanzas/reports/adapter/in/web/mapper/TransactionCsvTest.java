package com.finanzas.reports.adapter.in.web.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.reports.application.readmodel.ExportedTransaction;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class TransactionCsvTest {

    private static String line(String account, String note) {
        return TransactionCsv.line(new ExportedTransaction(LocalDate.parse("2026-12-05"), "EXPENSE", "POSTED", account, "Comida",
                new BigDecimal("1234.50"), "PEN", null, new BigDecimal("1234.50"), note, null, null));
    }

    private static String note(String note) {
        String line = line("Efectivo", note);
        return line.substring("2026-12-05,Egreso,Registrado,Efectivo,Comida,1234.50,PEN,,1234.50,".length(), line.length() - ",,\r\n".length());
    }

    @Test
    void una_linea_en_el_orden_de_la_cabecera() {
        assertThat(line("Efectivo", "Mercado")).isEqualTo("2026-12-05,Egreso,Registrado,Efectivo,Comida,1234.50,PEN,,1234.50,Mercado,,\r\n");
        assertThat(TransactionCsv.line(new ExportedTransaction(LocalDate.parse("2026-12-06"), "TRANSFER", "PLANNED", "Dólares", null,
                new BigDecimal("100.00"), "USD", new BigDecimal("3.74000000"), new BigDecimal("374.00"), null, "Casa", "Visa")))
                .isEqualTo("2026-12-06,Transferencia,Pendiente,Dólares,,100.00,USD,3.74000000,374.00,,Casa,Visa\r\n");
        assertThat(TransactionCsv.HEADER.split(",")).hasSize(12);
        assertThat(TransactionCsv.HEADER).startsWith("\uFEFFfecha,").endsWith("\r\n");
    }

    @Test
    void comas_comillas_y_saltos_de_linea_van_entre_comillas() {
        assertThat(note("Pan, leche")).isEqualTo("\"Pan, leche\"");
        assertThat(note("Tele de 55\"")).isEqualTo("\"Tele de 55\"\"\"");
        assertThat(note("Uno\nDos")).isEqualTo("\"Uno\nDos\"");
        assertThat(note("Uno\rDos")).isEqualTo("\"Uno\rDos\"");
    }

    @Test
    void un_texto_que_parece_una_formula_no_se_ejecuta() {
        for (String formula : new String[] {"=1+1", "+51999", "-5", "@SUM(A1)", "\tx"}) {
            assertThat(note(formula)).isEqualTo("'" + formula);
        }
        assertThat(note("=HYPERLINK(\"http://x\",\"y\")")).isEqualTo("\"'=HYPERLINK(\"\"http://x\"\",\"\"y\"\")\"");
        assertThat(line("=Caja", null)).contains(",'=Caja,");
        assertThat(note("2+2")).isEqualTo("2+2");
    }
}
