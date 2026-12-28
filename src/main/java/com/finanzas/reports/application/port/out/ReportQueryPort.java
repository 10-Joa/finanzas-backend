package com.finanzas.reports.application.port.out;

import com.finanzas.identity.api.CardCriterion;
import com.finanzas.reports.application.readmodel.CategoryTotal;
import com.finanzas.reports.application.readmodel.CommitmentTotal;
import com.finanzas.reports.application.readmodel.ExportedTransaction;
import com.finanzas.reports.application.readmodel.PeriodTotals;
import com.finanzas.reports.application.readmodel.ReportTransaction;
import com.finanzas.shared.domain.DateRange;
import com.finanzas.shared.domain.Language;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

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

    /** Egresos por categoría, de mayor a menor. Suman lo mismo que los egresos de los totales del mismo rango. */
    Flux<CategoryTotal> expensesByCategory(WorkspaceId workspaceId, DateRange range, CardCriterion criterion);

    /** Egresos hechos con tarjetas de crédito, por categoría, de mayor a menor. */
    Flux<CategoryTotal> cardPurchasesByCategory(WorkspaceId workspaceId, DateRange range);

    /** Pagos conocidos y sin hacer. {@code months} abarca meses completos. */
    Flux<CommitmentTotal> commitments(WorkspaceId workspaceId, DateRange months);

    /** Unidades de {@code base} por 1 de cada moneda, con el último tipo de cambio guardado hasta {@code on}. */
    Mono<Map<String, BigDecimal>> ratesTo(WorkspaceId workspaceId, Currency base, LocalDate on);

    /** Lo mismo que {@link #transactions}, con nombres en lugar de ids. Se lee por partes: sirve para rangos largos. El idioma es el del tipo de una cuenta repetida. */
    Flux<ExportedTransaction> export(WorkspaceId workspaceId, DateRange range, Language language);
}
