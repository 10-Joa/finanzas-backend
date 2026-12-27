package com.finanzas.identity.adapter.in.web.dto;

import com.finanzas.identity.application.port.in.DeleteAccountUseCase.SpaceChoice;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** Cuerpo de POST /me/deletion. {@code spaces}: una decisión por cada espacio propio con más miembros. */
public record AccountDeletionRequest(@NotBlank @Size(max = 200) String password, @Size(max = 200) List<@Valid @NotNull Space> spaces) {

    public record Space(@NotNull UUID workspaceId, @NotBlank @Size(max = 10) String action, UUID newOwnerId, @Size(max = 254) String email) {
    }

    public List<SpaceChoice> choices() {
        return spaces == null ? List.of()
                : spaces.stream().map(s -> new SpaceChoice(s.workspaceId(), s.action(), s.newOwnerId(), s.email())).toList();
    }
}
