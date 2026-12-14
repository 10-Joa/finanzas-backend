package com.finanzas.identity.adapter.out.persistence;

import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.ModuleName;
import com.finanzas.identity.domain.Workspace;
import java.util.Arrays;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/** Adaptador de salida: espacios en PostgreSQL (tabla workspaces). */
@Repository
class R2dbcWorkspaceRepository implements WorkspaceRepository {

    private final DatabaseClient db;

    R2dbcWorkspaceRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Workspace> save(Workspace workspace) {
        String[] modules = workspace.enabledModules().stream().map(ModuleName::name).sorted().toArray(String[]::new);
        return db.sql("INSERT INTO workspaces (id, name, base_currency, timezone, week_starts_on, card_accounting_mode, enabled_modules) "
                        + "VALUES (:id, :name, :currency, :timezone, :week, :mode, :modules)")
                .bind("id", workspace.id().value())
                .bind("name", workspace.name())
                .bind("currency", workspace.baseCurrency().getCurrencyCode())
                .bind("timezone", workspace.timezone().getId())
                .bind("week", workspace.weekStartsOn().name())
                .bind("mode", workspace.cardAccountingMode().name())
                .bind("modules", modules)
                .fetch().rowsUpdated()
                .thenReturn(workspace);
    }
}
