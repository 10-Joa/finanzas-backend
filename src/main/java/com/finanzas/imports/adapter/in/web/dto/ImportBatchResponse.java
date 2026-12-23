package com.finanzas.imports.adapter.in.web.dto;

import com.finanzas.imports.domain.ImportBatch;
import java.util.UUID;

public record ImportBatchResponse(UUID id, String status, String fileName, int totalRows, int okRows, int duplicateRows,
                                  int errorRows) {

    public static ImportBatchResponse of(ImportBatch b) {
        return new ImportBatchResponse(b.id(), b.status().name(), b.fileName(), b.totalRows(), b.okRows(), b.duplicateRows(), b.errorRows());
    }
}
