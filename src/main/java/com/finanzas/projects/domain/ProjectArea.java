package com.finanzas.projects.domain;

import java.util.UUID;

/** Área opcional que agrupa trabajos (cocina, sala). */
public record ProjectArea(UUID id, UUID projectId, String name, int sortOrder) {

    public static ProjectArea create(UUID projectId, String name, Integer sortOrder) {
        return new ProjectArea(UUID.randomUUID(), projectId, Inputs.name(name), sortOrder == null ? 0 : sortOrder);
    }

    public ProjectArea revise(String newName, Integer newSortOrder) {
        return new ProjectArea(id, projectId, Inputs.name(newName), newSortOrder == null ? sortOrder : newSortOrder);
    }
}
