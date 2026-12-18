package com.finanzas.ledger.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Cuerpo de POST /categories y PUT /categories/{id}. El tipo lo valida el caso de uso (VALIDATION_ERROR con el campo). */
public record CategoryRequest(@NotBlank @Size(max = 80) String name, @NotBlank @Size(max = 10) String kind, UUID parentId) {
}
