package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Currency;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** La moneda base del espacio y qué día es «hoy» en su calendario (reloj + zona horaria del espacio). */
@Component
class LedgerContext {

    /** @param base moneda base del espacio; @param today hoy en la zona horaria del espacio */
    record Ctx(Currency base, LocalDate today) {
    }

    private final WorkspaceSettingsProvider settings;
    private final Clock clock;

    LedgerContext(WorkspaceSettingsProvider settings, Clock clock) {
        this.settings = settings;
        this.clock = clock;
    }

    Mono<Ctx> forWorkspace(WorkspaceId workspaceId) {
        return settings.find(workspaceId)
                .switchIfEmpty(Mono.error(() -> new NotFoundException("El espacio")))
                .map(s -> new Ctx(s.baseCurrency(), clock.instant().atZone(s.timezone()).toLocalDate()));
    }
}
