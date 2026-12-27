package com.finanzas.audit.domain;

import com.finanzas.shared.domain.UserId;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Un cambio del historial. {@code changes}: por campo, el valor de antes y el de después. {@code id} crece con cada entrada.
 * {@code userName}: cómo se llama hoy quien lo hizo, aunque ya no sea miembro. */
public record AuditEntry(long id, UserId userId, String userName, String entity, UUID entityId, String action, Map<String, Object> changes, Instant at,
                         UUID requestId) {
}
