package com.finanzas.projects.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProjectAreaRequest(@NotBlank @Size(max = 120) String name, Integer sortOrder) {
}
