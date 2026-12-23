package com.finanzas.audit.application.port.in;

import com.finanzas.audit.domain.AuditEntry;
import java.util.List;

/** {@code nextCursor} es null en la última página. */
public record AuditPage(List<AuditEntry> items, String nextCursor) {
}
