package com.finanzas.identity.application.port.out;

import java.time.Duration;
import java.util.Optional;

/** Cuenta los intentos de inicio de sesión fallidos para bloquear temporalmente. */
public interface LoginAttemptTracker {

    /** Si la clave está bloqueada, cuánto falta para que se desbloquee. */
    Optional<Duration> lockedFor(String key);

    void recordFailure(String key);

    void reset(String key);
}
