package com.finanzas.reports.application.readmodel;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Una fila por categoría con gasto en el rango, de mayor a menor. */
public record CategoryReport(List<Row> rows) {

    public static final int AVERAGE_MONTHS = 6;
    static final String CARD_PAYMENTS = "Pago de tarjetas";
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /** {@code average} y {@code variationPct} son null si no se pidió comparar; la variación también si el promedio es 0. */
    public record Row(UUID categoryId, String name, BigDecimal amount, BigDecimal average, BigDecimal variationPct) {
    }

    public static CategoryReport of(List<CategoryTotal> totals) {
        return new CategoryReport(totals.stream().map(t -> new Row(t.categoryId(), nameOf(t), t.amount(), null, null)).toList());
    }

    /** {@code previous}: lo gastado en los {@value #AVERAGE_MONTHS} meses anteriores; {@code scale}: decimales de la moneda base. */
    public static CategoryReport compared(List<CategoryTotal> totals, List<CategoryTotal> previous, int scale) {
        Map<UUID, BigDecimal> before = new HashMap<>();
        previous.forEach(t -> before.put(t.categoryId(), t.amount()));
        return new CategoryReport(totals.stream().map(t -> {
            BigDecimal average = before.getOrDefault(t.categoryId(), BigDecimal.ZERO)
                    .divide(BigDecimal.valueOf(AVERAGE_MONTHS), scale, RoundingMode.HALF_UP);
            BigDecimal variation = average.signum() == 0 ? null
                    : t.amount().subtract(average).multiply(HUNDRED).divide(average, 2, RoundingMode.HALF_UP);
            return new Row(t.categoryId(), nameOf(t), t.amount(), average, variation);
        }).toList());
    }

    private static String nameOf(CategoryTotal total) {
        return total.categoryId() == null ? CARD_PAYMENTS : total.name();
    }
}
