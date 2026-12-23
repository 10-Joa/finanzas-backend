package com.finanzas.imports.adapter.out.parser;

import com.finanzas.imports.domain.SourceTable;
import com.finanzas.shared.domain.ValidationException;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

/** CSV en UTF-8 (con o sin BOM) o Windows-1252, separado por coma, punto y coma, tabulador o barra. */
final class CsvReader {

    /** Cada celda ocupa memoria aunque esté vacía: las mismas que admite un Excel (100 columnas por fila). */
    static final int MAX_CELLS = SourceTable.MAX_ROWS * 100;
    private static final char[] SEPARATORS = {',', ';', '\t', '|'};

    private CsvReader() {
    }

    static SourceTable read(byte[] content) {
        String text = decode(content);
        if (text.isBlank()) {
            throw new ValidationException("file", "El archivo está vacío");
        }
        if (text.chars().anyMatch(c -> c < ' ' && c != '\t' && c != '\n' && c != '\r')) {
            throw SourceTable.notAllowed("El archivo debe ser CSV o Excel (.xlsx)");
        }
        char separator = separator(text);
        if (count(text, separator) > MAX_CELLS) {
            throw SourceTable.tooLarge();   // antes de leerlo: el lector crea una fila entera de golpe
        }
        CSVFormat format = CSVFormat.DEFAULT.builder().setDelimiter(separator).setIgnoreEmptyLines(true).setTrailingData(true)
                .setLenientEof(true).get();
        List<List<String>> rows = new ArrayList<>();
        try (CSVParser parser = CSVParser.parse(new StringReader(text), format)) {
            for (CSVRecord record : parser) {
                List<String> cells = record.toList();
                if (cells.stream().allMatch(String::isBlank)) {
                    continue;
                }
                rows.add(cells);
                if (rows.size() > SourceTable.MAX_ROWS + 1) {
                    throw SourceTable.tooManyRows();
                }
            }
        } catch (IOException | UncheckedIOException | IllegalStateException e) {
            throw new ValidationException("file", "No se pudo leer el CSV: revisa las comillas de la fila " + rows.size());
        }
        if (rows.isEmpty()) {
            throw new ValidationException("file", "El archivo está vacío");
        }
        return new SourceTable(rows.getFirst(), List.copyOf(rows.subList(1, rows.size())), false);
    }

    private static String decode(byte[] content) {
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(content)).toString();
        } catch (CharacterCodingException notUtf8) {
            text = new String(content, Charset.forName("windows-1252"));   // lo que guarda Excel en español
        }
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }

    /** El que más aparece en la cabecera. */
    private static char separator(String text) {
        String header = text.strip().lines().findFirst().orElse("");
        char best = SEPARATORS[0];
        for (char candidate : SEPARATORS) {
            if (count(header, candidate) > count(header, best)) {
                best = candidate;
            }
        }
        return best;
    }

    private static long count(String text, char separator) {
        return text.chars().filter(c -> c == separator).count();
    }
}
