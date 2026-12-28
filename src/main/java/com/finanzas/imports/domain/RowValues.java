package com.finanzas.imports.domain;

import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Lee los textos de una fila. Cada error es una {@link ValidationException} con el motivo, para mostrarlo junto a la fila. */
public final class RowValues {

    private static final List<DateTimeFormatter> DATES = List.of(format("uuuu-MM-dd"), format("d/M/uuuu"), format("d-M-uuuu"));
    private static final LocalDate EXCEL_EPOCH = LocalDate.of(1899, 12, 30);
    private static final Map<String, String> TYPES = Map.of("ingreso", "INCOME", "income", "INCOME", "egreso", "EXPENSE",
            "gasto", "EXPENSE", "expense", "EXPENSE", "transferencia", "TRANSFER", "transfer", "TRANSFER");
    private static final Map<String, String> STATUSES = Map.of("registrado", "POSTED", "posted", "POSTED",
            "pendiente", "PLANNED", "pending", "PLANNED", "planned", "PLANNED");

    private static final Pattern INNER_FORMULA = Pattern.compile("([;\\t]\\s*)'([=+\\-@])");

    private final Map<String, String> data;

    public RowValues(Map<String, String> data) {
        this.data = data;
    }

    /** Excel guarda una fecha como el número de días desde el 30/12/1899; lo que no parezca eso se devuelve igual. */
    public static String fromExcelDate(String value) {
        return value.matches("[0-9]{4,5}") ? EXCEL_EPOCH.plusDays(Long.parseLong(value)).toString() : value;
    }

    /** El texto de la columna, o null si está vacía. Quita los apóstrofos con que se protegen los textos que parecen fórmulas. */
    public String text(ImportColumn column) {
        String value = data.get(column.key());
        if (value == null || value.isBlank()) {
            return null;
        }
        String clean = INNER_FORMULA.matcher(value.strip()).replaceAll("$1$2");
        return clean.length() > 1 && clean.charAt(0) == '\'' && "=+-@".indexOf(clean.charAt(1)) >= 0 ? clean.substring(1) : clean;
    }

    public LocalDate date() {
        String value = text(ImportColumn.DATE);
        if (value == null) {
            throw new ValidationException("date", "Falta la fecha");
        }
        for (DateTimeFormatter format : DATES) {
            try {
                return LocalDate.parse(value, format);
            } catch (DateTimeParseException tryNext) {
                // se prueba el siguiente formato
            }
        }
        throw new ValidationException("date", "Fecha inválida: usa AAAA-MM-DD o DD/MM/AAAA");
    }

    /** INCOME, EXPENSE o TRANSFER. Sin columna de tipo decide el signo del monto, como en los extractos de los bancos. */
    public String type() {
        String value = text(ImportColumn.TYPE);
        if (value == null) {
            return signedAmount().signum() < 0 ? "EXPENSE" : "INCOME";
        }
        String type = TYPES.get(Texts.key(value));
        if (type == null) {
            throw new ValidationException("type", "Tipo inválido: usa Ingreso, Egreso o Transferencia");
        }
        return type;
    }

    /** POSTED si no se indica. */
    public String status() {
        String value = text(ImportColumn.STATUS);
        String status = value == null ? "POSTED" : STATUSES.get(Texts.key(value));
        if (status == null) {
            throw new ValidationException("status", "Estado inválido: usa Registrado o Pendiente");
        }
        return status;
    }

    /** Positivo. Con signo negativo solo se acepta si no hay columna de tipo. */
    public BigDecimal amount() {
        BigDecimal amount = signedAmount();
        return text(ImportColumn.TYPE) == null ? amount.abs() : amount;
    }

    private BigDecimal signedAmount() {
        BigDecimal amount = number(ImportColumn.AMOUNT);
        if (amount == null) {
            throw new ValidationException("amount", "Falta el monto");
        }
        return amount;
    }

    /** Un monto o un tipo de cambio opcional; null si está vacío. */
    public BigDecimal number(ImportColumn column) {
        String value = text(column);
        if (value == null) {
            return null;
        }
        BigDecimal number = parse(value.replaceAll("(?i)^([+-]?)\\s*(S/\\.?|US\\$|\\$|€|PEN|USD|EUR)", "$1").replaceAll("[\\s\\u00A0]", ""),
                column == ImportColumn.EXCHANGE_RATE);
        if (number == null) {
            throw new ValidationException(column.key(), "Número inválido: «" + shorten(value) + "»");
        }
        return number;
    }

    /**
     * Acepta 1234.50, 1,234.50, 1.234,50 y 36,5. Con un solo separador y tres cifras detrás no se sabe si son miles o
     * decimales: la coma se toma por miles (1,234) y el punto se rechaza (1.234), salvo en un tipo de cambio.
     */
    private static BigDecimal parse(String text, boolean rate) {
        String digits;
        if (text.matches("[+-]?[0-9]{1,3}(,[0-9]{3})+(\\.[0-9]+)?") && !rate) {
            digits = text.replace(",", "");
        } else if (text.matches("[+-]?[0-9]{1,3}(\\.[0-9]{3})+,[0-9]+") || text.matches("[+-]?[0-9]{1,3}(\\.[0-9]{3}){2,}")) {
            digits = text.replace(".", "").replace(',', '.');
        } else if (text.matches("[+-]?[0-9]+([.,][0-9]+)?") && (rate || !text.matches(".*[.,][0-9]{3}"))) {
            digits = text.replace(',', '.');
        } else {
            return null;
        }
        return digits.length() > 30 ? null : new BigDecimal(digits);
    }

    private static String shorten(String value) {
        return value.length() > 30 ? value.substring(0, 30) + "…" : value;
    }

    private static DateTimeFormatter format(String pattern) {
        return DateTimeFormatter.ofPattern(pattern).withResolverStyle(ResolverStyle.STRICT);
    }
}
