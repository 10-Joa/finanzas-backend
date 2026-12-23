package com.finanzas.imports.application.port.in;

import com.finanzas.imports.domain.ImportBatch;
import com.finanzas.imports.domain.ImportRow;
import java.util.List;

public record ImportPreview(ImportBatch batch, List<ImportRow> rows) {
}
