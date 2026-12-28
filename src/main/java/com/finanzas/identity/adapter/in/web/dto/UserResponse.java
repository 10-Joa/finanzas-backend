package com.finanzas.identity.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;

/** Esquema User del contrato. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record UserResponse(UUID id, String email, String name, String locale, boolean emailVerified, Instant deletionAt,
                           String accentColor) {
}
