package com.finanzas.reports.adapter.in.web.mapper;

import com.finanzas.reports.application.readmodel.ExportedTransaction;
import com.finanzas.shared.domain.Language;
import java.math.BigDecimal;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * El CSV de los movimientos: separado por comas y con las comillas de RFC 4180. Empieza con la marca BOM para que Excel lo
 * lea como UTF-8 y no estropee las tildes. Lo que se escribe en cada idioma lo entiende también la importación.
 */
public final class TransactionCsv {

    private static final String EOL = "\r\n";
    private static final Pattern INNER_FORMULA = Pattern.compile("([;\\t]\\s*)([=+\\-@])");

    private static final String SPANISH_HEADER = "\uFEFFfecha,tipo,estado,cuenta,categoría,monto,moneda,tipo de cambio,"
            + "monto en moneda base,nota,proyecto,cuenta destino" + EOL;
    private static final String ENGLISH_HEADER = "\uFEFFdate,type,status,account,category,amount,currency,exchange rate,"
            + "amount in base currency,note,project,to account" + EOL;

    private static final Map<String, String> SPANISH = Map.of("INCOME", "Ingreso", "EXPENSE", "Egreso", "TRANSFER", "Transferencia",
            "POSTED", "Registrado", "PLANNED", "Pendiente");
    private static final Map<String, String> ENGLISH = Map.of("INCOME", "Income", "EXPENSE", "Expense", "TRANSFER", "Transfer",
            "POSTED", "Posted", "PLANNED", "Pending");

    private TransactionCsv() {
    }

    public static String header(Language language) {
        return language.pick(SPANISH_HEADER, ENGLISH_HEADER);
    }

    public static String line(ExportedTransaction t, Language language) {
        Map<String, String> words = language.pick(SPANISH, ENGLISH);
        return Stream.of(t.date().toString(), words.get(t.type()), words.get(t.status()), text(t.account()), text(t.category()),
                        number(t.amount()), t.currency(), number(t.exchangeRate()), number(t.amountBase()), text(t.note()),
                        text(t.project()), text(t.toAccount()))
                .collect(Collectors.joining(",", "", EOL));
    }

    private static String number(BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }

    /**
     * Un texto que empieza como una fórmula lleva un apóstrofo delante: al abrirlo, la hoja de cálculo no lo ejecuta. También
     * tras {@code ;} o un tabulador, que en algunos equipos separan columnas. Al importar se quitan ({@code RowValues}).
     */
    private static String text(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String start = "=+-@\t\r\n".indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        String safe = INNER_FORMULA.matcher(start).replaceAll("$1'$2");
        boolean quoted = safe.chars().anyMatch(c -> c == ',' || c == ';' || c == '\t' || c == '"' || c == '\r' || c == '\n');
        return quoted ? '"' + safe.replace("\"", "\"\"") + '"' : safe;
    }
}
