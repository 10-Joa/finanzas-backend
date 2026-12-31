package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Pagar una tarjeta y su segunda moneda a la vez: se registra todo o nada. Rol mínimo: EDITOR. */
public interface PayCardUseCase {

    Mono<CardPayment> pay(WorkspaceAccess access, UUID cardId, CardPaymentCommand command, String idempotencyKey);
}
