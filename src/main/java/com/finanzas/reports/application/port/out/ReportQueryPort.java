package com.finanzas.reports.application.port.out;

import com.finanzas.identity.api.CardCriterion;
import com.finanzas.reports.application.readmodel.PeriodTotals;
import com.finanzas.reports.application.readmodel.ReportTransaction;
import com.finanzas.shared.domain.DateRange;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import reactor.core.publisher.Flux;

/**
 * Consultas de los reportes. Los totales cuentan solo movimientos POSTED no borrados, en la moneda base, según el
 * criterio de tarjetas. Los periodos sin movimientos no vienen: los completa el caso de uso.
 */
public interface ReportQueryPort {

    /** Totales por semana; {@code weeks} empieza en el primer día de una semana y las semanas se cuentan desde ahí. */
    Flux<PeriodTotals> totalsByWeek(WorkspaceId workspaceId, DateRange weeks, CardCriterion criterion);

    /** Totales por mes; {@code accountId} (opcional) limita a una cuenta, como origen o destino. */
    Flux<PeriodTotals> totalsByMonth(WorkspaceId workspaceId, DateRange range, UUID accountId, CardCriterion criterion);

    /** Todos los movimientos no borrados del rango (también los PLANNED), del más antiguo al más reciente. */
    Flux<ReportTransaction> transactions(WorkspaceId workspaceId, DateRange range);
}
