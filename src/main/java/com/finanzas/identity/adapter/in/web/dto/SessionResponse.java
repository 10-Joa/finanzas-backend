package com.finanzas.identity.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.finanzas.identity.domain.ActiveSession;
import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record SessionResponse(UUID id, String device, Instant startedAt, Instant lastUsedAt, boolean current) {

    public static SessionResponse of(ActiveSession s, UUID currentId) {
        return new SessionResponse(s.id(), s.device(), s.startedAt(), s.lastUsedAt(), s.id().equals(currentId));
    }
}
