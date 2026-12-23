package com.finanzas.identity.adapter.out.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.TestClock;
import com.finanzas.identity.support.TestProperties;
import java.time.Duration;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class InMemoryLoginAttemptTrackerTest {

    private final TestClock clock = new TestClock();
    private final InMemoryLoginAttemptTracker tracker = new InMemoryLoginAttemptTracker(TestProperties.defaults(), clock);

    private boolean blocked(String key) {
        return tracker.tryAcquire(key).isPresent();
    }

    @Test
    void admite_el_maximo_y_libera_al_pasar_el_tiempo() {
        assertThat(List.of(blocked("ana@correo.com"), blocked("ana@correo.com"), blocked("ana@correo.com"), blocked("ana@correo.com")))
                .containsExactly(false, false, false, true);
        clock.advance(Duration.ofMinutes(14));
        assertThat(blocked("ana@correo.com")).isTrue();   // insistir no lo quita ni lo alarga
        clock.advance(Duration.ofMinutes(1));
        assertThat(blocked("ana@correo.com")).isFalse();
    }

    @Test
    void cada_correo_cuenta_aparte_y_reset_limpia() {
        for (int i = 0; i < 4; i++) {
            blocked("a@correo.com");
        }
        assertThat(blocked("b@correo.com")).isFalse();
        tracker.reset("a@correo.com");
        assertThat(blocked("a@correo.com")).isFalse();
    }

    @Test
    void de_muchos_intentos_a_la_vez_solo_pasa_el_maximo() {
        long allowed = IntStream.range(0, 500).parallel().filter(i -> !blocked("ana@correo.com")).count();
        assertThat(allowed).isEqualTo(3);
    }
}
