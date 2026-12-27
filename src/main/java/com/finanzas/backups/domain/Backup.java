package com.finanzas.backups.domain;

import com.finanzas.shared.domain.BusinessRuleException;

/** Lo que vale para toda copia. Una línea por fila: así se lee y se escribe sin tenerla entera en memoria. */
public final class Backup {

    public static final String FORMAT = "finanzas-backup";
    /** Sube cuando una copia nueva ya no la entendería una versión anterior del servidor. */
    public static final int VERSION = 1;
    /** El mismo tope al descargar y al cargar: una copia que no se puede cargar no sirve. */
    public static final long MAX_BYTES = 100L * 1024 * 1024;
    /** Una foto de 5 MB en base64 ocupa casi 7. */
    public static final int MAX_LINE_BYTES = 8 * 1024 * 1024;
    /** De las demás filas: caben de sobra sus textos. */
    public static final int MAX_ROW_CHARS = 64 * 1024;

    private Backup() {
    }

    public static BusinessRuleException invalid(String why) {
        return new BusinessRuleException("BACKUP_INVALID", "Esta copia no se puede cargar: " + why);
    }

    public static BusinessRuleException tooLarge() {
        return new BusinessRuleException("FILE_TOO_LARGE", "La copia pasa de 100 MB");
    }
}
