package com.finanzas.identity.domain;

import java.time.Instant;
import java.util.UUID;

/** Una sesión abierta. {@code lastUsedAt} es la última vez que se renovó. */
public record ActiveSession(UUID id, String device, Instant startedAt, Instant lastUsedAt) {
}
