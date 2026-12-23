package com.finanzas.reports.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CategoryReportResponse(List<Row> rows) {

    /** {@code categoryId} falta en el pago de tarjetas; {@code average} y {@code variationPct}, si no hay con qué comparar. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Row(UUID categoryId, String name, BigDecimal amount, BigDecimal average, BigDecimal variationPct) {
    }
}
