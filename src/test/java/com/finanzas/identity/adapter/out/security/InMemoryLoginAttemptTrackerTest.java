package com.finanzas.identity.adapter.out.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.TestClock;
import com.finanzas.identity.support.TestProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class InMemoryLoginAttemptTrackerTest {

    private final TestClock clock = new TestClock();
    private final InMemoryLoginAttemptTracker tracker = new InMemoryLoginAttemptTracker(TestProperties.defaults(), clock);

    @Test
    void bloquea_al_llegar_al_maximo_y_libera_al_pasar_el_tiempo() {
        tracker.recordFailure("ana@correo.com");
        tracker.recordFailure("ana@correo.com");
        assertThat(tracker.lockedFor("ana@correo.com").isPresent()).isFalse();
        tracker.recordFailure("ana@correo.com");
        assertThat(tracker.lockedFor("ana@correo.com").isPresent()).isTrue();
        clock.advance(Duration.ofMinutes(16));
        assertThat(tracker.lockedFor("ana@correo.com").isPresent()).isFalse();
    }

    @Test
    void cada_correo_cuenta_aparte_y_reset_limpia() {
        for (int i = 0; i < 3; i++) {
            tracker.recordFailure("a@correo.com");
        }
        assertThat(tracker.lockedFor("b@correo.com").isPresent()).isFalse();
        tracker.reset("a@correo.com");
        assertThat(tracker.lockedFor("a@correo.com").isPresent()).isFalse();
    }
}
