package com.finanzas.projects.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.api.RegisteredTransaction;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Los pagos de un proyecto SON movimientos de ledger: aquí no se guarda dinero. */
public interface ProjectPaymentsUseCase {

    Mono<RegisteredTransaction> pay(WorkspaceAccess access, UUID projectId, ProjectPaymentCommand command, String idempotencyKey);

    /** Programa todos los pagos acordados o ninguno. */
    Flux<RegisteredTransaction> schedule(WorkspaceAccess access, UUID projectId, PaymentPlanCommand command);
}
