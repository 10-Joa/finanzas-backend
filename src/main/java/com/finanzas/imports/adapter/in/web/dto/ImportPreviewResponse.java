package com.finanzas.imports.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.finanzas.imports.application.port.in.ImportPreview;
import java.util.List;
import java.util.Map;

public record ImportPreviewResponse(ImportBatchResponse batch, List<Row> rows) {

    /** Una fila ya importada se muestra como OK: el estado del lote dice si se confirmó. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Row(int index, String status, String error, Map<String, String> data) {
    }

    public static ImportPreviewResponse of(ImportPreview preview) {
        return new ImportPreviewResponse(ImportBatchResponse.of(preview.batch()), preview.rows().stream()
                .map(r -> new Row(r.index(), r.isValid() ? "OK" : r.status().name(), r.error(), r.data())).toList());
    }
}
