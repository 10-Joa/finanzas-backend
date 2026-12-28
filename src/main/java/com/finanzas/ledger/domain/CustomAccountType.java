package com.finanzas.ledger.domain;

import com.finanzas.shared.domain.Language;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

/** Tipo de cuenta creado en el espacio («Caja», «Inversión»…). Es una etiqueta: sus cuentas son siempre dinero que se tiene. */
public record CustomAccountType(UUID id, WorkspaceId workspaceId, String name) {

    public static final int MAX_NAME_LENGTH = 40;

    public CustomAccountType {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(workspaceId, "workspaceId");
        if (name == null || name.isBlank()) {
            throw new ValidationException("name", "El nombre del tipo es obligatorio");
        }
        name = name.strip();
        if (name.length() > MAX_NAME_LENGTH) {
            throw new ValidationException("name", "El nombre admite hasta " + MAX_NAME_LENGTH + " caracteres");
        }
    }

    public static CustomAccountType create(WorkspaceId workspaceId, String name) {
        return new CustomAccountType(UUID.randomUUID(), workspaceId, name);
    }

    public CustomAccountType rename(String newName) {
        return new CustomAccountType(id, workspaceId, newName);
    }

    /** Un segundo «Efectivo» o «Cash» no se distinguiría del que ya trae la app. */
    public boolean isNamedLikeABuiltIn() {
        return Stream.of(AccountType.values()).flatMap(type -> Stream.of(Language.values()).map(type::label))
                .anyMatch(name::equalsIgnoreCase);
    }
}
