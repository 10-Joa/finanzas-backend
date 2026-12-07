package com.finanzas.shared.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Identifica un espacio. Todo puerto de repositorio exige un WorkspaceId:
 * no existe ningún método que consulte datos sin él.
 */
public record WorkspaceId(UUID value) {

    public WorkspaceId {
        Objects.requireNonNull(value, "value");
    }

    public static WorkspaceId of(String value) {
        return new WorkspaceId(UUID.fromString(value));
    }
}
