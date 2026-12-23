package com.finanzas.projects.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.projects.domain.ProjectArea;
import com.finanzas.projects.domain.ProjectItem;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface ManageAreasAndItemsUseCase {

    Mono<ProjectArea> createArea(WorkspaceAccess access, UUID projectId, AreaCommand command);

    Mono<ProjectArea> updateArea(WorkspaceAccess access, UUID projectId, UUID areaId, AreaCommand command);

    /** 409 AREA_NOT_EMPTY si tiene trabajos. */
    Mono<Void> deleteArea(WorkspaceAccess access, UUID projectId, UUID areaId);

    Mono<ProjectItem> createItem(WorkspaceAccess access, UUID projectId, ItemCommand command);

    Mono<ProjectItem> updateItem(WorkspaceAccess access, UUID projectId, UUID itemId, ItemCommand command);

    /** 409 ITEM_HAS_PAYMENTS si tiene movimientos, también programados. */
    Mono<Void> deleteItem(WorkspaceAccess access, UUID projectId, UUID itemId);
}
