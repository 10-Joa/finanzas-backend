package com.finanzas.identity.support;

import com.finanzas.identity.application.IdentityProperties;
import java.time.Duration;

public final class TestProperties {

    private TestProperties() {
    }

    /** 3 intentos antes de bloquear, para que las pruebas sean cortas. */
    public static IdentityProperties defaults() {
        return withDeletionGrace(Duration.ofDays(14));
    }

    public static IdentityProperties withDeletionGrace(Duration grace) {
        return new IdentityProperties("keys/test-private.pem", "keys/test-public.pem", false, "finanzas-api",
                Duration.ofMinutes(15), Duration.ofDays(30), Duration.ofMinutes(1), Duration.ofMinutes(15), true, Duration.ofHours(24),
                "PEN", "America/Lima", 3, Duration.ofMinutes(15), 5, 30, grace, "http://localhost:4200");
    }
}
