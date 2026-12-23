package com.finanzas.identity.adapter.out.security;

import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.identity.application.port.out.LoginAttemptTracker;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Component;

/**
 * Cuenta los intentos de inicio de sesión por correo en memoria. Sirve para una sola instancia del servidor;
 * si se despliegan varias, hay que moverlo a un almacenamiento compartido (por ejemplo Redis).
 */
@Component
public class InMemoryLoginAttemptTracker implements LoginAttemptTracker {

    private record State(int attempts, Instant lockedUntil, Instant lastAttempt) {
    }

    private static final int CLEAN_FROM = 10_000;

    private final ConcurrentHashMap<String, State> states = new ConcurrentHashMap<>();
    private final IdentityProperties properties;
    private final Clock clock;

    public InMemoryLoginAttemptTracker(IdentityProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public Optional<Duration> tryAcquire(String key) {
        Instant now = clock.instant();
        if (states.size() >= CLEAN_FROM) {
            // Los correos los elige quien intenta entrar: lo viejo se olvida para que la memoria no crezca sin fin.
            states.values().removeIf(s -> !now.isBefore(s.lastAttempt().plus(properties.lockDuration())));
        }
        AtomicReference<Duration> wait = new AtomicReference<>();
        states.compute(key, (k, current) -> {
            wait.set(null);
            if (current != null && current.lockedUntil() != null && now.isBefore(current.lockedUntil())) {
                wait.set(Duration.between(now, current.lockedUntil()));
                return current;   // un intento que llega tarde no acorta ni borra el bloqueo
            }
            int attempts = current == null || current.lockedUntil() != null ? 1 : current.attempts() + 1;
            return new State(attempts, attempts >= properties.maxLoginAttempts() ? now.plus(properties.lockDuration()) : null, now);
        });
        return Optional.ofNullable(wait.get());
    }

    @Override
    public void reset(String key) {
        states.remove(key);
    }
}
