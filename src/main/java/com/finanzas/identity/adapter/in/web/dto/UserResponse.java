package com.finanzas.identity.adapter.in.web.dto;

import java.util.UUID;

/** Esquema User del contrato. */
public record UserResponse(UUID id, String email, String name, String locale, boolean emailVerified) {
}
