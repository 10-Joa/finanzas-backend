package com.finanzas.identity.application.port.in;

import reactor.core.publisher.Mono;

/** Elimina las cuentas cuyo plazo ya pasó. */
public interface EraseDueAccountsUseCase {

    /** Recuerda por correo, unos días antes, a quien pidió eliminar su cuenta. Una vez a cada una; responde a cuántas. */
    Mono<Long> remindDue();

    /** Cuántas eliminó. Si una falla, sigue con las demás y se reintenta la próxima vez. */
    Mono<Long> eraseDue();
}
