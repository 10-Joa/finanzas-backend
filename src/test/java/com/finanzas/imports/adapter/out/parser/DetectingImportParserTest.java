package com.finanzas.imports.adapter.out.parser;

import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.imports.domain.SourceTable;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ValidationException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DetectingImportParserTest {

    private final DetectingImportParser parser = new DetectingImportParser();

    private SourceTable csv(String text) {
        return parser.parse(text.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] zip(String... namesAndContents) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (int i = 0; i < namesAndContents.length; i += 2) {
                zip.putNextEntry(new ZipEntry(namesAndContents[i]));
                zip.write(namesAndContents[i + 1].getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    private static String sheet(String rows) {
        return "<?xml version=\"1.0\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>" + rows
                + "</sheetData></worksheet>";
    }

    private void rejected(String code, byte[] content) {
        assertThat(Expect.thrown(BusinessRuleException.class, () -> parser.parse(content)).code()).isEqualTo(code);
    }

    @ParameterizedTest
    @ValueSource(strings = {",", ";", "\t", "|"})
    void reconoce_el_separador(String s) {
        SourceTable table = csv("fecha" + s + "monto" + s + "nota\r\n2026-12-07" + s + "5" + s + "\"a" + s + " \"\"b\"\"\nc\"\r\n\r\n" + s + s + "\r\n");
        assertThat(table.header()).containsExactly("fecha", "monto", "nota");
        assertThat(table.rows()).containsExactly(List.of("2026-12-07", "5", "a" + s + " \"b\"\nc"));
        assertThat(table.excelDates()).isFalse();
    }

    @Test
    void un_csv_casi_solo_de_separadores_se_rechaza_sin_leerlo() {
        rejected("FILE_TOO_LARGE", ",".repeat(SourceTable.MAX_BYTES).getBytes(StandardCharsets.UTF_8));
        rejected("FILE_TOO_LARGE", ("a;b\n" + ";".repeat(CsvReader.MAX_CELLS)).getBytes(StandardCharsets.UTF_8));
        assertThat(csv("fecha,monto\n" + "2026-12-07,5\n".repeat(SourceTable.MAX_ROWS)).rows()).hasSize(SourceTable.MAX_ROWS);
    }

    @Test
    void una_celda_repetida_o_enorme_no_multiplica_la_memoria() {
        byte[] file = zip("xl/worksheets/sheet1.xml", sheet("<row><c t=\"s\">" + "<v>0</v>".repeat(5000) + "</c><c t=\"inlineStr\"><is>"
                        + ("<t>" + "y".repeat(700) + "</t>").repeat(50) + "</is></c><c><v>" + "9".repeat(3_000_000) + "</v></c></row>"),
                "xl/sharedStrings.xml", "<sst><si><t>" + "x".repeat(1_000_000) + "</t></si></sst>");
        SourceTable table = assertTimeoutPreemptively(Duration.ofSeconds(3), () -> parser.parse(file));
        assertThat(table.header()).hasSize(3).allMatch(cell -> cell.length() == SourceTable.MAX_CELL_CHARS);
    }

    @Test
    void el_limite_al_descomprimir_es_de_todo_el_archivo() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] block = new byte[1024 * 1024];
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (int i = 0; i < 4; i++) {
                zip.putNextEntry(new ZipEntry("xl/media/" + i));
                for (long written = 0; written < XlsxReader.MAX_UNZIPPED / 3; written += block.length) {
                    zip.write(block);
                }
            }
            zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
        }
        rejected("FILE_TOO_LARGE", out.toByteArray());
    }

    @Test
    void demasiados_textos_compartidos_se_rechazan() {
        rejected("FILE_TOO_LARGE", zip("xl/worksheets/sheet1.xml", sheet("<row><c t=\"s\"><v>0</v></c></row>"),
                "xl/sharedStrings.xml", "<sst>" + "<si/>".repeat(300_001) + "</sst>"));
        rejected("FILE_TOO_LARGE", zip("xl/worksheets/sheet1.xml", sheet("<row><c t=\"s\"><v>0</v></c></row>"),
                "xl/sharedStrings.xml", "<sst>" + ("<si><t>" + "x".repeat(1000) + "</t></si>").repeat(10_001) + "</sst>"));
    }

    @Test
    void lee_utf8_con_bom_y_el_texto_de_excel_en_espanol() {
        assertThat(csv("\uFEFFcategoría\nCafé\n").header()).containsExactly("categoría");
        assertThat(parser.parse("categoría\nCafé\n".getBytes(Charset.forName("windows-1252"))).rows()).containsExactly(List.of("Café"));
    }

    @Test
    void rechaza_lo_que_no_es_una_tabla() {
        rejected("FILE_TYPE_NOT_ALLOWED", new byte[] {(byte) 0x89, 'P', 'N', 'G', 0, 1, 2});
        rejected("FILE_TYPE_NOT_ALLOWED", new byte[] {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, 1});
        rejected("FILE_TYPE_NOT_ALLOWED", zip("word/document.xml", "<a/>"));
        rejected("FILE_TYPE_NOT_ALLOWED", zip("xl/worksheets/sheet1.xml", "<sin cerrar"));
        rejected("FILE_TOO_LARGE", new byte[SourceTable.MAX_BYTES + 1]);
        Expect.thrown(ValidationException.class, () -> csv(" \n "));
        Expect.thrown(ValidationException.class, () -> csv(""));
        Expect.thrown(ValidationException.class, () -> csv(",,\n,,\n"));
    }

    @Test
    void admite_5000_filas_y_no_mas() {
        assertThat(csv("fecha\n" + "x\n".repeat(SourceTable.MAX_ROWS)).rows()).hasSize(SourceTable.MAX_ROWS);
        rejected("FILE_TOO_LARGE", ("fecha\n" + "x\n".repeat(SourceTable.MAX_ROWS + 1)).getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void lee_un_excel_con_celdas_vacias_textos_compartidos_y_numeros_imprecisos() {
        byte[] file = zip("[Content_Types].xml", "<Types/>",
                "xl/worksheets/sheet2.xml", sheet("<row><c><v>9</v></c></row>"),
                "xl/worksheets/sheet1.xml", sheet("<row r=\"1\"><c r=\"A1\" t=\"s\"><v>0</v></c><c r=\"C1\" t=\"inlineStr\"><is><t>nota</t></is></c></row>"
                        + "<row r=\"2\"><c r=\"A2\"><v>46363</v></c><c r=\"B2\"><v>0.30000000000000004</v></c><c r=\"C2\" t=\"str\"><f>1</f><v>hola</v></c></row>"
                        + "<row r=\"3\"><c r=\"A3\"/></row><row r=\"4\"><c r=\"B4\" t=\"e\"><v>#N/A</v></c><c r=\"C4\"><v>1.5E3</v></c></row>"),
                "xl/worksheets/sheet3.xml", sheet("<row><c><v>9</v></c></row>"),
                "xl/sharedStrings.xml", "<sst><si><r><t>fe</t></r><r><t>cha</t></r><rPh><t>no</t></rPh></si></sst>");
        SourceTable table = parser.parse(file);
        assertThat(table.header()).containsExactly("fecha", "", "nota");
        assertThat(table.rows()).containsExactly(List.of("46363", "0.3", "hola"), List.of("", "", "1500"));
        assertThat(table.excelDates()).isTrue();
    }

    @Test
    void un_excel_no_puede_leer_archivos_del_servidor() {
        byte[] file = zip("xl/worksheets/sheet1.xml", "<?xml version=\"1.0\"?><!DOCTYPE a [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>"
                + "<worksheet><sheetData><row><c t=\"str\"><v>&x;</v></c></row></sheetData></worksheet>");
        try {
            assertThat(parser.parse(file).header()).allMatch(String::isBlank);
        } catch (BusinessRuleException | ValidationException rejected) {
            assertThat(rejected.getMessage()).doesNotContain("root");
        }
    }

    @Test
    void un_excel_que_se_infla_al_abrirlo_se_corta() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
            byte[] block = new byte[1024 * 1024];
            for (long written = 0; written <= XlsxReader.MAX_UNZIPPED; written += block.length) {
                zip.write(block);
            }
        }
        assertThat(out.size()).isLessThan(SourceTable.MAX_BYTES);
        rejected("FILE_TOO_LARGE", out.toByteArray());
    }
}
