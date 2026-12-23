package com.finanzas.reports.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.reports.application.readmodel.CommitmentsReport;
import reactor.core.publisher.Mono;

/** Pagos ya conocidos de los próximos meses. Rol mínimo: VIEWER. */
public interface GetCommitmentsQuery {

    /** @param months cuántos meses, contando el que está en curso */
    Mono<CommitmentsReport> commitments(WorkspaceAccess access, int months);
}
