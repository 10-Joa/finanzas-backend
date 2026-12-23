package com.finanzas.imports.domain;

import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.List;
import java.util.UUID;

/** Un archivo subido y lo que se hizo con él: se previsualiza, se confirma (crea movimientos) y se puede deshacer. */
public record ImportBatch(UUID id, WorkspaceId workspaceId, ImportStatus status, String fileName, UserId createdBy,
                          int totalRows, int okRows, int duplicateRows, int errorRows) {

    private static final int MAX_NAME_LENGTH = 200;

    public static ImportBatch previewed(WorkspaceId workspaceId, String fileName, UserId createdBy, List<ImportRow> rows) {
        return new ImportBatch(UUID.randomUUID(), workspaceId, ImportStatus.PREVIEWED, cleanName(fileName), createdBy, 0, 0, 0, 0)
                .counting(rows);
    }

    public ImportBatch confirmed(List<ImportRow> rows) {
        if (status != ImportStatus.PREVIEWED) {
            throw invalidState("Solo se puede confirmar un lote previsualizado");
        }
        return with(ImportStatus.CONFIRMED).counting(rows);
    }

    /** También descarta uno que no se llegó a confirmar. */
    public ImportBatch undone() {
        if (status != ImportStatus.CONFIRMED && status != ImportStatus.PREVIEWED) {
            throw invalidState("El lote ya se deshizo");
        }
        return with(ImportStatus.UNDONE);
    }

    private ImportBatch with(ImportStatus newStatus) {
        return new ImportBatch(id, workspaceId, newStatus, fileName, createdBy, totalRows, okRows, duplicateRows, errorRows);
    }

    private ImportBatch counting(List<ImportRow> rows) {
        int ok = (int) rows.stream().filter(ImportRow::isValid).count();
        int duplicate = (int) rows.stream().filter(r -> r.status() == RowStatus.DUPLICATE).count();
        return new ImportBatch(id, workspaceId, status, fileName, createdBy, rows.size(), ok, duplicate, rows.size() - ok - duplicate);
    }

    private static ConflictException invalidState(String message) {
        return new ConflictException("IMPORT_INVALID_STATE", message);
    }

    /** Solo el nombre, sin carpetas ni caracteres de control. */
    private static String cleanName(String name) {
        String clean = name == null ? "" : name.replaceAll(".*[/\\\\]", "").replaceAll("\\p{Cntrl}", "").strip();
        if (clean.isEmpty()) {
            return "archivo";
        }
        return clean.length() > MAX_NAME_LENGTH ? clean.substring(0, MAX_NAME_LENGTH) : clean;
    }
}
