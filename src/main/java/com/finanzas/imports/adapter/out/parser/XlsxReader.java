package com.finanzas.imports.adapter.out.parser;

import com.finanzas.imports.domain.SourceTable;
import com.finanzas.shared.domain.ValidationException;
import java.io.ByteArrayInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * La primera hoja de un Excel (.xlsx), leída a medida que se descomprime. No resuelve entidades XML ni descomprime sin
 * límite: un archivo pequeño no puede ocupar la memoria ni leer nada de fuera.
 */
final class XlsxReader {

    /** Lo que puede ocupar descomprimido todo el archivo, sumando lo que lleva dentro. */
    static final long MAX_UNZIPPED = 50L * 1024 * 1024;
    private static final int MAX_SHARED_TEXTS = 300_000;
    private static final int MAX_SHARED_CHARS = 10_000_000;
    private static final int MAX_DIGITS = 40;
    private static final int MAX_COLUMNS = 100;
    private static final int MAX_ENTRIES = 1000;
    private static final MathContext EXCEL_PRECISION = new MathContext(15);
    private static final Pattern SHEET = Pattern.compile("xl/worksheets/sheet([0-9]+)\\.xml");

    private XlsxReader() {
    }

    static SourceTable read(byte[] content) {
        try {
            String sheet = firstSheet(content);
            List<String> shared = new ArrayList<>();
            open(content, "xl/sharedStrings.xml", xml -> readSharedStrings(xml, shared));
            List<List<String>> rows = new ArrayList<>();
            open(content, sheet, xml -> readRows(xml, shared, rows));
            if (rows.isEmpty()) {
                throw new ValidationException("file", "El archivo está vacío");
            }
            return new SourceTable(rows.getFirst(), List.copyOf(rows.subList(1, rows.size())), true);
        } catch (IOException | XMLStreamException | NumberFormatException e) {
            throw SourceTable.notAllowed("No se pudo leer el Excel: guárdalo de nuevo como .xlsx o como CSV");
        }
    }

    /** La de número menor: los programas las numeran en el orden en que se crearon. */
    private static String firstSheet(byte[] content) throws IOException {
        String first = null;
        long lowest = Long.MAX_VALUE;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(content))) {
            Limited limited = new Limited(zip);
            int entries = 0;
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (++entries > MAX_ENTRIES) {
                    break;
                }
                Matcher name = SHEET.matcher(entry.getName());
                if (name.matches() && name.group(1).length() < 10 && Long.parseLong(name.group(1)) < lowest) {
                    lowest = Long.parseLong(name.group(1));
                    first = entry.getName();
                }
                limited.skipAll();
            }
        }
        if (first == null) {
            throw SourceTable.notAllowed("El archivo debe ser CSV o Excel (.xlsx)");
        }
        return first;
    }

    private interface Reading {
        void accept(XMLStreamReader xml) throws XMLStreamException;
    }

    private static void open(byte[] content, String name, Reading reading) throws IOException, XMLStreamException {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(content))) {
            Limited limited = new Limited(zip);
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (entry.getName().equals(name)) {
                    XMLInputFactory factory = XMLInputFactory.newDefaultFactory();
                    factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
                    factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
                    reading.accept(factory.createXMLStreamReader(limited));
                    return;
                }
                limited.skipAll();
            }
        }
    }

    /** Un texto puede venir en varios trozos {@code <t>} (con formatos distintos); los de {@code <rPh>} son pronunciación. */
    private static void readSharedStrings(XMLStreamReader xml, List<String> shared) throws XMLStreamException {
        StringBuilder text = new StringBuilder();
        long chars = 0;
        while (xml.hasNext()) {
            int event = xml.next();
            if (event == XMLStreamConstants.START_ELEMENT) {
                switch (xml.getLocalName()) {
                    case "si" -> text.setLength(0);
                    case "t" -> readText(xml, text);
                    case "rPh" -> skip(xml);
                    default -> { }
                }
            } else if (event == XMLStreamConstants.END_ELEMENT && xml.getLocalName().equals("si")) {
                shared.add(text.toString());
                chars += text.length();
                if (shared.size() > MAX_SHARED_TEXTS || chars > MAX_SHARED_CHARS) {
                    throw SourceTable.tooLarge();
                }
            }
        }
    }

    private static void readRows(XMLStreamReader xml, List<String> shared, List<List<String>> rows) throws XMLStreamException {
        List<String> row = new ArrayList<>();
        int column = -1;
        String type = null;
        StringBuilder inline = new StringBuilder();
        while (xml.hasNext()) {
            int event = xml.next();
            if (event == XMLStreamConstants.START_ELEMENT) {
                switch (xml.getLocalName()) {
                    case "row" -> {
                        row = new ArrayList<>();
                        column = -1;
                    }
                    case "c" -> {
                        String reference = xml.getAttributeValue(null, "r");
                        column = reference == null ? column + 1 : columnOf(reference);
                        type = xml.getAttributeValue(null, "t");
                        inline.setLength(0);
                    }
                    case "v" -> put(row, column, value(type, readText(xml, new StringBuilder()), shared));
                    case "t" -> put(row, column, readText(xml, inline));
                    case "rPh" -> skip(xml);
                    default -> { }
                }
            } else if (event == XMLStreamConstants.END_ELEMENT && xml.getLocalName().equals("row")
                    && row.stream().anyMatch(cell -> !cell.isBlank())) {
                rows.add(row);
                if (rows.size() > SourceTable.MAX_ROWS + 1) {
                    throw SourceTable.tooManyRows();
                }
            }
        }
    }

    private static void put(List<String> row, int column, String text) {
        if (column < 0 || column >= MAX_COLUMNS) {
            return;
        }
        while (row.size() <= column) {
            row.add("");
        }
        row.set(column, text);
    }

    /** Añade a {@code text} el contenido del elemento, hasta lo que admite una celda: lo demás se lee y se descarta. */
    private static String readText(XMLStreamReader xml, StringBuilder text) throws XMLStreamException {
        for (int event = xml.next(); event != XMLStreamConstants.END_ELEMENT; event = xml.next()) {
            if (event == XMLStreamConstants.START_ELEMENT) {
                throw new XMLStreamException("Elemento inesperado dentro de un texto");
            }
            if (event == XMLStreamConstants.CHARACTERS || event == XMLStreamConstants.CDATA || event == XMLStreamConstants.SPACE) {
                int free = SourceTable.MAX_CELL_CHARS - text.length();
                if (free > 0) {
                    String piece = xml.getText();
                    text.append(piece, 0, Math.min(free, piece.length()));
                }
            }
        }
        return text.toString();
    }

    /** Un número se guarda con sus 15 cifras significativas: Excel escribe 0.1+0.2 como 0.30000000000000004. */
    private static String value(String type, String raw, List<String> shared) {
        if ("s".equals(type)) {
            int position = Integer.parseInt(raw.strip());
            return position >= 0 && position < shared.size() ? shared.get(position) : "";
        }
        if ((type == null || "n".equals(type)) && raw.strip().length() <= MAX_DIGITS) {
            BigDecimal number = new BigDecimal(raw.strip()).round(EXCEL_PRECISION).stripTrailingZeros();
            return Math.abs((long) number.scale()) > 30 ? raw : number.toPlainString();
        }
        return "e".equals(type) ? "" : raw;
    }

    /** «B7» es la columna 1. */
    private static int columnOf(String reference) {
        int column = 0;
        for (int i = 0; i < reference.length() && Character.isLetter(reference.charAt(i)) && column <= MAX_COLUMNS; i++) {
            column = column * 26 + (Character.toUpperCase(reference.charAt(i)) - 'A' + 1);
        }
        return column - 1;
    }

    private static void skip(XMLStreamReader xml) throws XMLStreamException {
        int depth = 1;
        while (depth > 0) {
            int event = xml.next();
            depth += event == XMLStreamConstants.START_ELEMENT ? 1 : event == XMLStreamConstants.END_ELEMENT ? -1 : 0;
        }
    }

    /** Corta si lo descomprimido, sumando todas las entradas leídas, pasa del límite. No cierra el zip. */
    private static final class Limited extends FilterInputStream {

        private long left = MAX_UNZIPPED;

        Limited(InputStream in) {
            super(in);
        }

        @Override
        public int read() throws IOException {
            int value = super.read();
            count(value < 0 ? 0 : 1);
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int read = super.read(buffer, offset, length);
            count(Math.max(read, 0));
            return read;
        }

        private void count(int bytes) {
            left -= bytes;
            if (left < 0) {
                throw SourceTable.tooLarge();
            }
        }

        void skipAll() throws IOException {
            byte[] buffer = new byte[8192];
            while (read(buffer, 0, buffer.length) >= 0) {
                // solo cuenta lo que ocupa
            }
        }

        @Override
        public void close() {
            // el ZipInputStream lo cierra quien lo abrió
        }
    }
}
