package com.finanzas.shared.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cuenta usos por clave en una ventana de tiempo, en memoria. Los que se crean con {@link #remembered} además
 * guardan la cuenta para después de un reinicio. Sirve para una sola instancia del servidor; con varias, cada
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
    /** Con nombre, lo usado sobrevive a un reinicio y las claves se guardan como huella. */
    private final String name;
    private final UsageStore store;

    public RequestLimiter(Clock clock, int max, Duration window) {
        this(clock, max, window, null, UsageStore.NONE);
    }

    private RequestLimiter(Clock clock, int max, Duration window, String name, UsageStore store) {
        this.clock = clock;
        this.max = max;
        this.window = window;
        this.name = name;
        this.store = store;
    }

    /** Uno cuya cuenta no se pierde al reiniciar el servidor: para los límites de horas o de un día. */
    public static RequestLimiter remembered(UsageStore store, String name, Clock clock, int max, Duration window) {
        RequestLimiter limiter = new RequestLimiter(clock, max, window, name, store);
        store.register(name, limiter);
        return limiter;
    }

    /** Lo que ya se había usado antes de reiniciar. Se suma a lo usado mientras se leía. */
    public void remember(String storedKey, Instant start, int uses) {
        if (clock.instant().isBefore(start.plus(window))) {
            windows.merge(storedKey, new Window(start, uses), (now, before) -> new Window(before.start(), Math.min(now.uses() + before.uses(), max + 1)));
        }
    }

    /** Anota un uso. Si con él se pasa del límite, devuelve cuánto falta para poder volver a intentarlo. */
    public Optional<Duration> use(String key) {
        Instant now = clock.instant();
        if (windows.size() >= CLEAN_FROM) {
            windows.values().removeIf(w -> !now.isBefore(w.start().plus(window)));   // las claves las elige quien llama: no crecen sin fin
        }
        String stored = stored(key);
        Window current = windows.compute(stored, (k, w) -> w == null || !now.isBefore(w.start().plus(window))
                ? new Window(now, 1) : new Window(w.start(), Math.min(w.uses() + 1, max + 1)));
        if (name != null) {
            store.save(name, stored, current.start(), current.uses());
        }
        return current.uses() <= max ? Optional.empty() : Optional.of(Duration.between(now, current.start().plus(window)));
    }

    /** Lo que falta para poder usarla otra vez, sin anotar nada; vacío si aún queda sitio. Para lo que solo cuenta si sale bien. */
    public Optional<Duration> exhausted(String key) {
        Instant now = clock.instant();
        return Optional.ofNullable(windows.get(stored(key))).filter(w -> w.uses() >= max && now.isBefore(w.start().plus(window)))
                .map(w -> Duration.between(now, w.start().plus(window)));
    }

    /** Olvida lo usado: al acertar, los intentos fallidos ya no cuentan. */
    public void forget(String key) {
        windows.remove(stored(key));
    }

    private String stored(String key) {
        if (name == null) {
            return key;
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
