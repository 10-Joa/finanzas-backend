package com.finanzas.projects.domain;

import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/** Limpieza y límites comunes a proyectos, áreas y trabajos. */
final class Inputs {

    static final int MAX_NAME = 120;
    private static final BigDecimal MAX_BUDGET = new BigDecimal("999999999999.99");

    private Inputs() {
    }

    static String name(String value) {
        String clean = text("name", value, MAX_NAME);
        if (clean == null) {
            throw new ValidationException("name", "El nombre es obligatorio");
        }
        return clean;
    }

    static String text(String field, String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String clean = value.strip();
        if (clean.length() > max) {
            throw new ValidationException(field, "Admite hasta " + max + " caracteres");
        }
        return clean;
    }

    static BigDecimal budget(String field, BigDecimal value) {
        if (value == null) {
            return null;
        }
        if (value.signum() < 0) {
            throw new ValidationException(field, "El presupuesto no puede ser negativo");
        }
        BigDecimal clean = value.setScale(2, RoundingMode.HALF_UP);
        if (clean.compareTo(MAX_BUDGET) > 0) {
            throw new ValidationException(field, "El presupuesto es demasiado grande");
        }
        return clean;
    }

    static void dates(LocalDate start, LocalDate end) {
        if (start != null && end != null && end.isBefore(start)) {
            throw new ValidationException("endDate", "La fecha de fin no puede ser anterior a la de inicio");
        }
    }
}
