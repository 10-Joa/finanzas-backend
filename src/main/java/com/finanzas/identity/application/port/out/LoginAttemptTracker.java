package com.finanzas.identity.application.port.out;

import java.time.Duration;
import java.util.Optional;

/** Cuenta los intentos de inicio de sesión para bloquear temporalmente. */
public interface LoginAttemptTracker {

    /**
     * Anota un intento ANTES de comprobar la contraseña, para que muchos a la vez no pasen todos. Si la clave ya está
     * bloqueada no lo anota y devuelve cuánto falta para que se desbloquee.
     */
    Optional<Duration> tryAcquire(String key);

    /** Entró bien: se olvidan sus intentos. */
    void reset(String key);
}
