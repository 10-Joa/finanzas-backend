package com.finanzas.audit.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.finanzas.audit.application.port.in.AuditPage;
import com.finanzas.shared.domain.Language;
import com.finanzas.shared.web.Translations;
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

    /** Se traduce el nombre de una cuenta eliminada; los demás los escribió cada persona. */
    public static AuditPageResponse of(AuditPage page, Language language) {
        return new AuditPageResponse(page.items().stream().map(e -> new Entry(e.id(), e.userId() == null ? null : e.userId().value(),
                Translations.to(language, e.userName()), e.entity(), e.entityId(), e.action(), e.changes(), e.at(), e.requestId())).toList(), page.nextCursor());
    }
}
