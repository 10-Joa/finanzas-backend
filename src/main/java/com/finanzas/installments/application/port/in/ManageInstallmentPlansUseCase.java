package com.finanzas.installments.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.installments.domain.InstallmentPlan;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Crear y borrar planes de cuotas. Rol mínimo: EDITOR. */
public interface ManageInstallmentPlansUseCase {

    Mono<InstallmentPlan> create(WorkspaceAccess access, CreatePlanCommand command);

    /** Solo si no tiene cuotas pagadas (409 PLAN_HAS_PAYMENTS). El movimiento de la compra se conserva. */
    Mono<Void> delete(WorkspaceAccess access, UUID planId);
}
