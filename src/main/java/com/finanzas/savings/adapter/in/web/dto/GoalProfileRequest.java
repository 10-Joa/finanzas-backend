package com.finanzas.savings.adapter.in.web.dto;

import jakarta.validation.constraints.Size;

public record GoalProfileRequest(
        @Size(max = 120) String destination,
        @Size(max = 120) String durationLabel,
        @Size(max = 300) String motivationQuote,
        @Size(max = 2000) String notes) {
}
