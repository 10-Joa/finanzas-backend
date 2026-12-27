package com.finanzas.audit.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.finanzas.audit.application.port.in.AuditPage;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuditPageResponse(List<Entry> items, String nextCursor) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Entry(long id, UUID userId, String userName, String entity, UUID entityId, String action, Map<String, Object> changes, Instant at,
                        UUID requestId) {
    }

    public static AuditPageResponse of(AuditPage page) {
        return new AuditPageResponse(page.items().stream().map(e -> new Entry(e.id(), e.userId() == null ? null : e.userId().value(),
                e.userName(), e.entity(), e.entityId(), e.action(), e.changes(), e.at(), e.requestId())).toList(), page.nextCursor());
    }
}
