package com.finanzas.imports.domain;

/** Estados de un lote. El archivo se analiza al subirlo, así que un lote guardado nace PREVIEWED. */
public enum ImportStatus {
    UPLOADED, PREVIEWED, CONFIRMED, UNDONE, FAILED
}
