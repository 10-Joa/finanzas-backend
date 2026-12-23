package com.finanzas.savings.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.savings.domain.GoalProgress;
import com.finanzas.savings.domain.GoalProjection;
import com.finanzas.savings.domain.TermOptions;
import java.math.BigDecimal;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Avance, simulador y opciones por plazo. No guardan nada. */
public interface GoalForecastQuery {

    Mono<GoalProgress> progress(WorkspaceAccess access, UUID goalId);

    Mono<GoalProjection> simulate(WorkspaceAccess access, UUID goalId, BigDecimal monthly);

    /** {@code years} opcional: agrega un plazo libre. */
    Mono<TermOptions> terms(WorkspaceAccess access, UUID goalId, BigDecimal years);
}
