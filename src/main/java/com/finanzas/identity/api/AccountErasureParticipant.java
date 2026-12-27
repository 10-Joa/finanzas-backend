package com.finanzas.identity.api;

import com.finanzas.shared.domain.UserId;
import reactor.core.publisher.Mono;

/**
 * Un módulo que guarda el nombre de una persona lo implementa para cambiarlo cuando esa persona elimina su cuenta. Corre
 * dentro de la misma transacción: o cambian las dos cosas o ninguna.
 */
public interface AccountErasureParticipant {

    Mono<Void> onAccountErased(UserId userId, String newName);
}
