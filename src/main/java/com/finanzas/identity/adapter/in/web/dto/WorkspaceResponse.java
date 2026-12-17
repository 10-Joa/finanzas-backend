package com.finanzas.identity.adapter.in.web.dto;

import java.util.List;
import java.util.UUID;

public record WorkspaceResponse(UUID id, String name, String baseCurrency, String timezone, String weekStartsOn,
                                String cardAccountingMode, List<String> enabledModules, String role) {
}
