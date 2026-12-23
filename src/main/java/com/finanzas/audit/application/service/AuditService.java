package com.finanzas.audit.application.service;

import com.finanzas.audit.application.port.in.AuditPage;
import com.finanzas.audit.application.port.in.ListAuditQuery;
import com.finanzas.audit.application.port.in.RecordAuditEntryUseCase;
import com.finanzas.audit.application.port.out.AuditRepository;
import com.finanzas.audit.domain.AuditCursor;
import com.finanzas.audit.domain.AuditEntry;
import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.shared.domain.EntityChangedEvent;
import com.finanzas.shared.domain.ValidationException;
import java.util.List;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class AuditService implements ListAuditQuery, RecordAuditEntryUseCase {

    private final AuditRepository entries;

    AuditService(AuditRepository entries) {
        this.entries = entries;
    }

    @Override
    public Mono<Void> record(EntityChangedEvent event) {
        return entries.append(event);
    }

    /** Pide una de más para saber si hay otra página sin hacer otra consulta. */
    @Override
    public Mono<AuditPage> list(WorkspaceAccess access, String entity, String cursor, Integer requested) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.OWNER);
            int limit = requested == null ? DEFAULT_LIMIT : requested;
            if (limit < 1 || limit > MAX_LIMIT) {
                throw new ValidationException("limit", "El límite debe estar entre 1 y " + MAX_LIMIT);
            }
            String filter = entity == null || entity.isBlank() ? null : entity.strip();
            AuditCursor before = cursor == null || cursor.isBlank() ? null : AuditCursor.decode(cursor);
            return entries.find(access.workspaceId(), filter, before, limit + 1).collectList().map(found -> {
                if (found.size() <= limit) {
                    return new AuditPage(found, null);
                }
                List<AuditEntry> items = List.copyOf(found.subList(0, limit));
                return new AuditPage(items, new AuditCursor(items.getLast().id()).encode());
            });
        });
    }
}
