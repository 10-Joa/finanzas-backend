package com.finanzas.identity.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;

/** Cuerpo de PUT /me/appearance. */
public record AppearanceRequest(@NotBlank String accentColor) {
}
