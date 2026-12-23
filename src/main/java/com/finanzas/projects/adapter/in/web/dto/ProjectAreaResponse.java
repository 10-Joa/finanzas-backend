package com.finanzas.projects.adapter.in.web.dto;

import com.finanzas.projects.domain.ProjectArea;
import java.util.UUID;

public record ProjectAreaResponse(UUID id, String name, int sortOrder) {

    public static ProjectAreaResponse of(ProjectArea a) {
        return new ProjectAreaResponse(a.id(), a.name(), a.sortOrder());
    }
}
