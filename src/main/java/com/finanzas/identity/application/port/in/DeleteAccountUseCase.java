package com.finanzas.identity.application.port.in;

import com.finanzas.shared.domain.UserId;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Eliminar mi cuenta, con unos días para arrepentirse. */
public interface DeleteAccountUseCase {

    /** Exige la contraseña y una decisión por cada espacio propio con más miembros. */
    Mono<UserView> request(UserId userId, String password, List<SpaceChoice> spaces);

    Mono<UserView> cancel(UserId userId);

    /** {@code action}: TRANSFER (con {@code newOwnerId}), INVITE (con {@code email}, para alguien que no es miembro) o DELETE. */
    record SpaceChoice(UUID workspaceId, String action, UUID newOwnerId, String email) {
    }
}
