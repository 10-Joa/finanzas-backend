package com.finanzas.identity.application.port.in;

import com.finanzas.shared.domain.UserId;
import reactor.core.publisher.Mono;

/** Cambia la contraseña del usuario autenticado, pidiendo la actual. */
public interface ChangePasswordUseCase {

    Mono<Void> change(UserId userId, String currentPassword, String newPassword);
}
