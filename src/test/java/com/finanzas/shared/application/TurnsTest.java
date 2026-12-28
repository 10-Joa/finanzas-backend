package com.finanzas.shared.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.TooManyRequestsException;
import org.junit.jupiter.api.Test;
import reactor.core.Disposable;
import reactor.core.publisher.Mono;

class TurnsTest {

    private final Turns turns = new Turns(2, 1, "Espera");

    private Disposable busy(String person) {
        return turns.with(person, Mono.never()).subscribe();
    }

    private String ask(String person) {
        return turns.with(person, Mono.just("hecho")).block();
    }

    @Test
    void con_los_turnos_ocupados_no_se_espera_y_al_irse_alguien_queda_sitio() {
        Disposable ana = busy("ana");
        Expect.thrown(TooManyRequestsException.class, () -> ask("ana"));   // uno por persona
        busy("beto");
        assertThat(Expect.thrown(TooManyRequestsException.class, () -> ask("carla")).getMessage()).isEqualTo("Espera");
        ana.dispose();
        assertThat(ask("carla")).isEqualTo("hecho");
        assertThat(ask("ana")).isEqualTo("hecho");
    }

    @Test
    void el_turno_se_devuelve_aunque_falle() {
        for (int i = 0; i < 5; i++) {
            Expect.thrown(IllegalStateException.class, () -> turns.with("ana", Mono.error(new IllegalStateException())).block());
        }
        assertThat(ask("ana")).isEqualTo("hecho");
    }
}
