package com.finanzas.installments.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.installments.domain.Installment;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Paga una cuota con el monto real: la cuota y sus movimientos se guardan juntos o no se guarda nada. Rol: EDITOR. */
public interface PayInstallmentUseCase {

    Mono<Installment> pay(WorkspaceAccess access, UUID planId, int number, PayInstallmentCommand command);
}
