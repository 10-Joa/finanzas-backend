package com.finanzas.imports.domain;

import java.util.Map;
import java.util.UUID;

/** Una fila del archivo. {@code index} empieza en 1 y no cuenta la cabecera; {@code data} es lo leído, por columna. */
public record ImportRow(int index, Map<String, String> data, RowStatus status, String error, UUID transactionId) {

    public static ImportRow error(int index, Map<String, String> data, String error) {
        return new ImportRow(index, data, RowStatus.ERROR, error, null);
    }

    public ImportRow imported(UUID newTransactionId) {
        return new ImportRow(index, data, RowStatus.IMPORTED, null, newTransactionId);
    }

    /** Importada o lista para importar. */
    public boolean isValid() {
        return status == RowStatus.OK || status == RowStatus.IMPORTED;
    }
}
