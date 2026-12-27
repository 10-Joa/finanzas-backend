package com.finanzas.identity.adapter.in.web.dto;

import java.util.UUID;

public record MemberResponse(UUID userId, String name, String email, String role, boolean leaving) {
}
