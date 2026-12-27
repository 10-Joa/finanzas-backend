package com.finanzas.identity.application.service;

import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.identity.application.port.out.AccountDeletionRepository;
import com.finanzas.identity.domain.PromisedSpace;
import com.finanzas.shared.domain.UserId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Cuando la persona elegida ya no puede quedarse con un espacio, su dueño tiene unos días para elegir a otra, aunque faltara menos. */
@Component
class LostHeirs {

    private static final Duration TIME_TO_CHOOSE = Duration.ofDays(3);

    private final AccountDeletionRepository deletions;
    private final IdentityProperties properties;
    private final Clock clock;

    LostHeirs(AccountDeletionRepository deletions, IdentityProperties properties, Clock clock) {
        this.deletions = deletions;
        this.properties = properties;
        this.clock = clock;
    }

    /** Mueve la fecha de los dueños a los que les quede poco y devuelve los espacios con la que vale. */
    Mono<List<PromisedSpace>> giveTime(Flux<PromisedSpace> lost) {
        return Mono.defer(() -> {
            Duration grace = properties.deletionGrace();
            // Si el plazo entero se configuró más corto, no se espera más que él
            Instant earliest = clock.instant().plus(TIME_TO_CHOOSE.compareTo(grace) < 0 ? TIME_TO_CHOOSE : grace);
            return lost.map(space -> space.notBefore(earliest))
                    .concatMap(space -> (space.postponed() ? deletions.postpone(space.owner(), earliest) : Mono.<Void>empty()).thenReturn(space))
                    .collectList();
        });
    }
}
