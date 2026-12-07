package com.finanzas.shared.domain;

import java.util.Objects;
import java.util.UUID;

/** Identifica a un usuario. */
public record UserId(UUID value) {

    public UserId {
        Objects.requireNonNull(value, "value");
    }

    public static UserId of(String value) {
        return new UserId(UUID.fromString(value));
    }
}
