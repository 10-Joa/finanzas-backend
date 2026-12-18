package com.finanzas.ledger.domain;

import com.finanzas.shared.domain.ValidationException;
import java.time.YearMonth;
import java.util.Objects;
import java.util.regex.Pattern;

/** Mes de un estado de cuenta, en formato YYYY-MM. */
public record StatementPeriod(YearMonth value) {

    private static final Pattern FORMAT = Pattern.compile("^[0-9]{4}-(0[1-9]|1[0-2])$");

    public StatementPeriod {
        Objects.requireNonNull(value, "value");
    }

    public static StatementPeriod parse(String text) {
        if (text == null || !FORMAT.matcher(text.strip()).matches()) {
            throw new ValidationException("period", "El periodo debe tener el formato YYYY-MM, por ejemplo 2026-12");
        }
        YearMonth month = YearMonth.parse(text.strip());
        if (month.getYear() < 2000 || month.getYear() > 2100) {
            throw new ValidationException("period", "El año del periodo debe estar entre 2000 y 2100");
        }
        return new StatementPeriod(month);
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
