package com.finanzas.shared.application;

import java.util.concurrent.ConcurrentHashMap;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Cuenta usos por clave en una ventana de tiempo, en memoria. Sirve para una sola instancia del servidor; con varias, cada
 * una cuenta por su lado y el límite real se multiplica.
 */
public final class RequestLimiter {

    private static final int CLEAN_FROM = 10_000;

    private record Window(Instant start, int uses) {
    }

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final Clock clock;
    private final int max;
    private final Duration window;

    public RequestLimiter(Clock clock, int max, Duration window) {
        this.clock = clock;
        this.max = max;
        this.window = window;
    }

    /** Anota un uso. Si con él se pasa del límite, devuelve cuánto falta para poder volver a intentarlo. */
    public Optional<Duration> use(String key) {
        Instant now = clock.instant();
        if (windows.size() >= CLEAN_FROM) {
            windows.values().removeIf(w -> !now.isBefore(w.start().plus(window)));   // las claves las elige quien llama: no crecen sin fin
        }
        Window current = windows.compute(key, (k, w) -> w == null || !now.isBefore(w.start().plus(window))
                ? new Window(now, 1) : new Window(w.start(), Math.min(w.uses() + 1, max + 1)));
        return current.uses() <= max ? Optional.empty() : Optional.of(Duration.between(now, current.start().plus(window)));
    }

    /** Lo que falta para poder usarla otra vez, sin anotar nada; vacío si aún queda sitio. Para lo que solo cuenta si sale bien. */
    public Optional<Duration> exhausted(String key) {
        Instant now = clock.instant();
        return Optional.ofNullable(windows.get(key)).filter(w -> w.uses() >= max && now.isBefore(w.start().plus(window)))
                .map(w -> Duration.between(now, w.start().plus(window)));
    }

    /** Olvida lo usado: al acertar, los intentos fallidos ya no cuentan. */
    public void forget(String key) {
        windows.remove(key);
    }
}
