package com.finanzas.identity.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record WorkspaceResponse(UUID id, String name, String baseCurrency, String timezone, String weekStartsOn,
                                String cardAccountingMode, List<String> enabledModules, String role, Instant deletionAt, String deletionReason) {
}
