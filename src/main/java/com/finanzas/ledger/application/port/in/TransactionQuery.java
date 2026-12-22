package com.finanzas.ledger.application.port.in;

import java.time.LocalDate;
import java.util.UUID;

/** Filtros y paginación de la lista de movimientos, tal como llegan (texto para tipo, estado y cursor). Todo opcional. */
public record TransactionQuery(LocalDate from, LocalDate to, UUID accountId, UUID categoryId, UUID projectId,
                               String type, String status, String cursor, Integer limit) {

    public static final int DEFAULT_LIMIT = 50;
    public static final int MAX_LIMIT = 200;
}
