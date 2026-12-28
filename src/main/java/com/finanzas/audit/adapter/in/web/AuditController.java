package com.finanzas.audit.adapter.in.web;

import com.finanzas.audit.adapter.in.web.dto.AuditPageResponse;
import com.finanzas.audit.application.port.in.ListAuditQuery;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.shared.application.RequestLanguage;
import com.finanzas.shared.web.CurrentWorkspace;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** Adaptador de entrada HTTP del historial. El espacio sale de {@code @CurrentWorkspace}; el rol (dueño) lo exige el caso de uso. */
@RestController
@RequestMapping("/api/v1/audit-log")
class AuditController {

    private final ListAuditQuery audit;

    AuditController(ListAuditQuery audit) {
        this.audit = audit;
    }

    @GetMapping
    Mono<AuditPageResponse> list(@CurrentWorkspace WorkspaceAccess access, @RequestParam(required = false) String entity,
                                 @RequestParam(required = false) String cursor, @RequestParam(required = false) Integer limit) {
        return audit.list(access, entity, cursor, limit).zipWith(RequestLanguage.current(), AuditPageResponse::of);
    }
}
