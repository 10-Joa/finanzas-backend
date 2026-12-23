package com.finanzas.recurring.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.recurring.domain.RecurringRule;
import reactor.core.publisher.Flux;

/** Las reglas del espacio, también las que están en pausa o terminaron. Rol mínimo: VIEWER. */
public interface ListRecurringRulesQuery {

    Flux<RecurringRule> list(WorkspaceAccess access);
}
