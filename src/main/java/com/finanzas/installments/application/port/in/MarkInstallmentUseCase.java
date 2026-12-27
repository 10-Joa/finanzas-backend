package com.finanzas.installments.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.installments.domain.Installment;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Decir que una cuota ya está pagada, o que aún no, sin registrar un pago: el dinero sale al pagar la tarjeta. Rol: EDITOR. */
public interface MarkInstallmentUseCase {

    Mono<Installment> mark(WorkspaceAccess access, UUID planId, int number, MarkInstallmentCommand command);
}
