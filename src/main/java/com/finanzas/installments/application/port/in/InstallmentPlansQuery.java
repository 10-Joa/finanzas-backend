package com.finanzas.installments.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.installments.domain.InstallmentPlan;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Los planes del espacio con su cronograma, también los terminados. Rol mínimo: VIEWER. */
public interface InstallmentPlansQuery {

    Flux<InstallmentPlan> list(WorkspaceAccess access);

    Mono<InstallmentPlan> get(WorkspaceAccess access, UUID planId);
}
