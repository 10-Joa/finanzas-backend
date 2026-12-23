package com.finanzas.projects.application.port.out;

import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Lo que se lee de los movimientos vinculados a un proyecto. */
public interface ProjectPaymentsQueryPort {

    /** Egresos confirmados, en la moneda base del espacio. */
    record Totals(Map<UUID, BigDecimal> byItem, BigDecimal withoutItem) {
    }

    Mono<Totals> totals(WorkspaceId workspaceId, UUID projectId);

    /** ¿Tiene algún movimiento, confirmado o programado? */
    Mono<Boolean> projectHasMovements(WorkspaceId workspaceId, UUID projectId);

    Mono<Boolean> itemHasMovements(WorkspaceId workspaceId, UUID itemId);
}
