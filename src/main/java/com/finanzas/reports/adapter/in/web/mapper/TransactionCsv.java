package com.finanzas.reports.adapter.in.web.mapper;

import com.finanzas.reports.application.readmodel.ExportedTransaction;
import java.math.BigDecimal;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * El CSV de los movimientos: separado por comas y con las comillas de RFC 4180. Empieza con la marca BOM para que Excel lo
 * lea como UTF-8 y no estropee las tildes.
 */
public final class TransactionCsv {

    private static final String EOL = "\r\n";

    public static final String HEADER = "\uFEFFfecha,tipo,estado,cuenta,categoría,monto,moneda,tipo de cambio,"
            + "monto en moneda base,nota,proyecto,cuenta destino" + EOL;

    private static final Map<String, String> TYPES = Map.of("INCOME", "Ingreso", "EXPENSE", "Egreso", "TRANSFER", "Transferencia");
    private static final Map<String, String> STATUSES = Map.of("POSTED", "Registrado", "PLANNED", "Pendiente");

    private TransactionCsv() {
    }

    public static String line(ExportedTransaction t) {
        return Stream.of(t.date().toString(), TYPES.get(t.type()), STATUSES.get(t.status()), text(t.account()), text(t.category()),
                        number(t.amount()), t.currency(), number(t.exchangeRate()), number(t.amountBase()), text(t.note()),
                        text(t.project()), text(t.toAccount()))
                .collect(Collectors.joining(",", "", EOL));
    }

    private static String number(BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }

    /** Un texto que empieza como una fórmula lleva un apóstrofo delante: al abrirlo, la hoja de cálculo no lo ejecuta. */
    private static String text(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String safe = "=+-@\t\r\n".indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        boolean quoted = safe.chars().anyMatch(c -> c == ',' || c == '"' || c == '\r' || c == '\n');
        return quoted ? '"' + safe.replace("\"", "\"\"") + '"' : safe;
    }
}
