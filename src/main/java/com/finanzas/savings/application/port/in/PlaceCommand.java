package com.finanzas.savings.application.port.in;

import java.math.BigDecimal;

public record PlaceCommand(String name, String note, BigDecimal estimatedCost, Boolean visited, Integer sortOrder) {
}
