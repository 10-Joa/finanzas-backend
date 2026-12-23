package com.finanzas.identity.adapter.out.security;

import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.identity.application.port.out.LoginAttemptTracker;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Cuenta los fallos de inicio de sesión por correo en memoria. Sirve para una sola instancia del servidor;
 * si se despliegan varias, hay que moverlo a un almacenamiento compartido (por ejemplo Redis).
 */
@Component
public class InMemoryLoginAttemptTracker implements LoginAttemptTracker {

    private record State(int failures, Instant lockedUntil, Instant lastFailure) {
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
    public Optional<Duration> lockedFor(String key) {
        State state = states.get(key);
        Instant now = clock.instant();
        if (state == null || state.lockedUntil() == null || !now.isBefore(state.lockedUntil())) {
            return Optional.empty();
        }
        return Optional.of(Duration.between(now, state.lockedUntil()));
    }

    @Override
    public void recordFailure(String key) {
        Instant now = clock.instant();
        if (states.size() >= CLEAN_FROM) {
            // Los correos los elige quien intenta entrar: lo viejo se olvida para que la memoria no crezca sin fin.
            states.values().removeIf(s -> !now.isBefore(s.lastFailure().plus(properties.lockDuration())));
        }
        states.compute(key, (k, current) -> {
            int failures = (current == null || isExpiredLock(current, now)) ? 1 : current.failures() + 1;
            if (failures >= properties.maxLoginAttempts()) {
                return new State(0, now.plus(properties.lockDuration()), now);
            }
            return new State(failures, null, now);
        });
    }

    @Override
    public void reset(String key) {
        states.remove(key);
    }

    private static boolean isExpiredLock(State state, Instant now) {
        return state.lockedUntil() != null && !now.isBefore(state.lockedUntil());
    }
}
