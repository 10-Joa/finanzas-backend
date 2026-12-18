package com.finanzas.ledger.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record CategoryResponse(UUID id, UUID parentId, String name, String kind, boolean archived) {
}
