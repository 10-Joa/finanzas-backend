package com.finanzas.installments.application.service;

import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** «Hoy» en la zona horaria del espacio. */
@Component
class WorkspaceToday {

    private final WorkspaceSettingsProvider settings;
    private final Clock clock;

    WorkspaceToday(WorkspaceSettingsProvider settings, Clock clock) {
        this.settings = settings;
        this.clock = clock;
    }

    Mono<LocalDate> in(WorkspaceId workspaceId) {
        return settings.find(workspaceId)
                .switchIfEmpty(Mono.error(() -> new NotFoundException("El espacio")))
                .map(ws -> clock.instant().atZone(ws.timezone()).toLocalDate());
    }
}
