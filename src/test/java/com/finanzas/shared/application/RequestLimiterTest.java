package com.finanzas.shared.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.TestClock;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class RequestLimiterTest {

    private final TestClock clock = new TestClock();
    private final RequestLimiter limiter = new RequestLimiter(clock, 2, Duration.ofMinutes(10));

    @Test
    void deja_pasar_hasta_el_limite_y_dice_cuanto_esperar() {
        assertThat(limiter.use("a")).isEmpty();
        clock.advance(Duration.ofMinutes(4));
        assertThat(limiter.use("a")).isEmpty();
        assertThat(limiter.use("a")).contains(Duration.ofMinutes(6));
        assertThat(limiter.use("b")).isEmpty();
    }

    @Test
    void al_pasar_la_ventana_se_empieza_de_cero() {
        limiter.use("a");
        limiter.use("a");
        limiter.use("a");
        clock.advance(Duration.ofMinutes(10));
        assertThat(limiter.use("a")).isEmpty();
        assertThat(limiter.use("a")).isEmpty();
        assertThat(limiter.use("a")).isPresent();
    }
}
