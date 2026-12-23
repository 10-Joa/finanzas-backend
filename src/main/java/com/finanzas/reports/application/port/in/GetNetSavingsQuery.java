package com.finanzas.reports.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.reports.application.readmodel.NetSavingsReport;
import reactor.core.publisher.Mono;

/** Ahorro neto de los últimos meses. Rol mínimo: VIEWER. */
public interface GetNetSavingsQuery {

    /** @param months cuántos meses, contando el que está en curso */
    Mono<NetSavingsReport> netSavings(WorkspaceAccess access, int months);
}
