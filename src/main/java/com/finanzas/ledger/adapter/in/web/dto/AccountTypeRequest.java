package com.finanzas.ledger.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cuerpo de POST /account-types y PUT /account-types/{id}. */
public record AccountTypeRequest(@NotBlank @Size(max = 40) String name) {
}
