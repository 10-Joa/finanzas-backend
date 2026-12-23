package com.finanzas.imports.domain;

import com.finanzas.shared.domain.BusinessRuleException;
import java.util.List;

/**
 * El contenido de un archivo, todavía como texto. {@code rows} no trae la cabecera ni las filas vacías.
 *
 * @param excelDates si las fechas pueden venir como el número de días de Excel
 */
public record SourceTable(List<String> header, List<List<String>> rows, boolean excelDates) {

    public static final int MAX_BYTES = 10 * 1024 * 1024;
    public static final int MAX_ROWS = 5000;
    /** Lo que se lee de cada celda. Ningún dato válido es tan largo: el resto se descarta. */
    public static final int MAX_CELL_CHARS = 1000;
    /** Lo que suma el texto de las columnas reconocidas: se guarda para poder mostrarlo. */
    public static final int MAX_CHARS = 5_000_000;

    public static BusinessRuleException tooLarge() {
        return new BusinessRuleException("FILE_TOO_LARGE", "El archivo es demasiado grande: puede pesar hasta 10 MB");
    }

    public static BusinessRuleException tooManyRows() {
        return new BusinessRuleException("FILE_TOO_LARGE", "El archivo puede tener hasta " + MAX_ROWS + " filas; divídelo en varios");
    }

    public static BusinessRuleException notAllowed(String message) {
        return new BusinessRuleException("FILE_TYPE_NOT_ALLOWED", message);
    }
}
