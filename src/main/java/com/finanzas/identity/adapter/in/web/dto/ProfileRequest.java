package com.finanzas.identity.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cuerpo de PUT /me. */
public record ProfileRequest(@NotBlank @Size(max = 120) String name) {
}
