package com.finanzas.identity.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;

/** {@code es} o {@code en}: lo comprueba el dominio. */
public record LanguageRequest(@NotBlank String language) {
}
