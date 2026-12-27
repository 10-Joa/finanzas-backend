package com.finanzas.identity.application.port.in;

import reactor.core.publisher.Mono;

/** Elimina las cuentas cuyo plazo ya pasó. */
public interface EraseDueAccountsUseCase {

    /** Cuántas eliminó. Si una falla, sigue con las demás y se reintenta la próxima vez. */
    Mono<Long> eraseDue();
}
