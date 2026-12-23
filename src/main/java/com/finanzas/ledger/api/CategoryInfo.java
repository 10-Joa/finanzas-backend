package com.finanzas.ledger.api;

import java.util.UUID;

/** Lo que otro módulo puede saber de una categoría. {@code kind}: INCOME o EXPENSE. */
public record CategoryInfo(UUID id, UUID parentId, String name, String kind, boolean archived) {
}
