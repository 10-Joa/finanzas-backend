package com.finanzas.shared.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.TestClock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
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

    /** El servidor se duerme a menudo: si al despertar empezara de cero, el límite diario no valdría. */
    @Test
    void uno_que_se_recuerda_sigue_contando_tras_reiniciar() {
        Map<String, Object[]> saved = new HashMap<>();
        UsageStore store = new UsageStore() {
            @Override
            public void register(String name, RequestLimiter restarted) {
                saved.forEach((key, row) -> restarted.remember(key, (Instant) row[0], (int) row[1]));
            }

            @Override
            public void save(String name, String key, Instant start, int uses) {
                saved.put(key, new Object[] {start, uses});
            }
        };
        RequestLimiter.remembered(store, "correos", clock, 2, Duration.ofDays(1)).use("ana@correo.com");
        assertThat(saved).hasSize(1).doesNotContainKey("ana@correo.com");   // guarda la huella, no el correo
        RequestLimiter again = RequestLimiter.remembered(store, "correos", clock, 2, Duration.ofDays(1));
        assertThat(again.use("ana@correo.com")).isEmpty();
        assertThat(again.use("ana@correo.com")).isPresent();
        clock.advance(Duration.ofDays(1));
        assertThat(RequestLimiter.remembered(store, "correos", clock, 2, Duration.ofDays(1)).use("ana@correo.com")).isEmpty();
    }
}
