package com.finanzas.projects.adapter.out.persistence;

import com.finanzas.ledger.api.ProjectLinkValidator;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/**
 * Lo que ledger pregunta antes de vincular un movimiento. Corre en la transacción que lo guarda y bloquea el proyecto en
 * modo compartido: si alguien lo está borrando, espera y después ya no lo encuentra.
 */
@Repository
class R2dbcProjectLinkValidator implements ProjectLinkValidator {

    private final DatabaseClient db;

    R2dbcProjectLinkValidator(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Void> check(WorkspaceId workspaceId, UUID projectId, UUID projectItemId) {
        return db.sql("SELECT id FROM projects WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL FOR KEY SHARE")
                .bind("id", projectId)
                .bind("ws", workspaceId.value())
                .map(row -> row.get("id", UUID.class))
                .one()
                .switchIfEmpty(Mono.error(() -> new ValidationException("projectId", "El proyecto no existe en este espacio")))
                .flatMap(found -> projectItemId == null ? Mono.empty() : checkItem(workspaceId, projectId, projectItemId));
    }

    private Mono<Void> checkItem(WorkspaceId workspaceId, UUID projectId, UUID itemId) {
        return db.sql("SELECT project_id FROM project_items WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL")
                .bind("id", itemId)
                .bind("ws", workspaceId.value())
                .map(row -> row.get("project_id", UUID.class))
                .one()
                .switchIfEmpty(Mono.error(() -> new ValidationException("projectItemId",
                        "El trabajo del proyecto no existe en este espacio")))
                .flatMap(owner -> owner.equals(projectId) ? Mono.empty()
                        : Mono.error(new BusinessRuleException("ITEM_NOT_IN_PROJECT", "El trabajo no pertenece al proyecto")));
    }
}
