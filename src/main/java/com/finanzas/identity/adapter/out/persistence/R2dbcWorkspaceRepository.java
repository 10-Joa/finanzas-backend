package com.finanzas.identity.adapter.out.persistence;

import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.CardAccountingMode;
import com.finanzas.identity.domain.ModuleName;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.SpaceDeletion;
import com.finanzas.identity.domain.WeekStart;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.Row;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Currency;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de salida: espacios en PostgreSQL (tabla workspaces). Un espacio con deleted_at no existe para la aplicación. */
@Repository
class R2dbcWorkspaceRepository implements WorkspaceRepository {

    private static final String COLUMNS = "w.id, w.name, w.base_currency, w.timezone, w.week_starts_on, "
            + "w.card_accounting_mode, w.enabled_modules, w.deletion_at, "
            + "(SELECT u.deletion_at FROM memberships o JOIN users u ON u.id = o.user_id WHERE o.workspace_id = w.id AND o.role = 'OWNER') "
            + "AS owner_deletion_at, "
            + "(SELECT CASE WHEN d.invitation_id IS NOT NULL THEN (SELECT CASE WHEN i.revoked_at IS NULL THEN 'NEW_OWNER_PENDING' "
            + "ELSE 'NEW_OWNER_LEFT' END FROM invitations i WHERE i.id = d.invitation_id) WHEN d.new_owner_id IS NULL THEN 'ACCOUNT' "
            + "WHEN NOT EXISTS (SELECT 1 FROM memberships h JOIN users hu ON hu.id = h.user_id "
            + "WHERE h.workspace_id = w.id AND h.user_id = d.new_owner_id AND hu.deletion_at IS NULL) THEN 'NEW_OWNER_LEFT' END "
            + "FROM account_deletion_spaces d WHERE d.workspace_id = w.id) AS account_reason";

    private final DatabaseClient db;

    R2dbcWorkspaceRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Workspace> save(Workspace workspace) {
        return db.sql("INSERT INTO workspaces (id, name, base_currency, timezone, week_starts_on, card_accounting_mode, enabled_modules) "
                        + "VALUES (:id, :name, :currency, :timezone, :week, :mode, :modules)")
                .bind("id", workspace.id().value())
                .bind("name", workspace.name())
                .bind("currency", workspace.baseCurrency().getCurrencyCode())
                .bind("timezone", workspace.timezone().getId())
                .bind("week", workspace.weekStartsOn().name())
                .bind("mode", workspace.cardAccountingMode().name())
                .bind("modules", modulesOf(workspace))
                .fetch().rowsUpdated()
                .thenReturn(workspace);
    }

    @Override
    public Mono<Workspace> findById(WorkspaceId id) {
        return db.sql("SELECT " + COLUMNS + " FROM workspaces w WHERE w.id = :id AND w.deleted_at IS NULL")
                .bind("id", id.value())
                .map((row, metadata) -> toWorkspace(row))
                .one();
    }

    @Override
    public Mono<Workspace> update(Workspace workspace) {
        return db.sql("UPDATE workspaces SET name = :name, base_currency = :currency, timezone = :timezone, "
                        + "week_starts_on = :week, card_accounting_mode = :mode, enabled_modules = :modules, "
                        + "updated_at = now(), version = version + 1 WHERE id = :id AND deleted_at IS NULL")
                .bind("id", workspace.id().value())
                .bind("name", workspace.name())
                .bind("currency", workspace.baseCurrency().getCurrencyCode())
                .bind("timezone", workspace.timezone().getId())
                .bind("week", workspace.weekStartsOn().name())
                .bind("mode", workspace.cardAccountingMode().name())
                .bind("modules", modulesOf(workspace))
                .fetch().rowsUpdated()
                .thenReturn(workspace);
    }

    @Override
    public Mono<Long> countOwnedForUpdate(UserId userId) {
        // No reserva la fila de la persona: cargar una copia tarda, y mientras tanto tiene que poder seguir usando la app
        return db.sql("SELECT pg_advisory_xact_lock(hashtextextended(:key, 0))").bind("key", "espacios:" + userId.value())
                .then()
                .then(Mono.defer(() -> db.sql("SELECT count(*) AS n FROM memberships WHERE user_id = :user AND role = 'OWNER'")
                        .bind("user", userId.value())
                        .map((row, metadata) -> row.get("n", Long.class))
                        .one()));
    }

    @Override
    public Flux<UserWorkspace> findByMember(UserId userId) {
        return db.sql("SELECT " + COLUMNS + ", m.role FROM memberships m JOIN workspaces w ON w.id = m.workspace_id "
                        + "WHERE m.user_id = :user AND w.deleted_at IS NULL ORDER BY m.created_at, w.name")
                .bind("user", userId.value())
                .map((row, metadata) -> new UserWorkspace(toWorkspace(row), Role.valueOf(row.get("role", String.class))))
                .all();
    }

    private static String[] modulesOf(Workspace workspace) {
        return workspace.enabledModules().stream().map(ModuleName::name).sorted().toArray(String[]::new);
    }

    private static Workspace toWorkspace(Row row) {
        Set<ModuleName> modules = EnumSet.noneOf(ModuleName.class);
        String[] stored = row.get("enabled_modules", String[].class);
        if (stored != null) {
            for (String module : stored) {
                modules.add(ModuleName.valueOf(module));
            }
        }
        return new Workspace(
                new WorkspaceId(row.get("id", UUID.class)),
                row.get("name", String.class),
                Currency.getInstance(row.get("base_currency", String.class).strip()),
                ZoneId.of(row.get("timezone", String.class)),
                WeekStart.valueOf(row.get("week_starts_on", String.class)),
                CardAccountingMode.valueOf(row.get("card_accounting_mode", String.class)),
                modules,
                deletionOf(row));
    }

    /** Si lo eliminó y además eliminó su cuenta, vale lo que llegue antes. */
    private static SpaceDeletion deletionOf(Row row) {
        Instant own = RowMapping.instant(row.get("deletion_at", OffsetDateTime.class));
        Instant account = RowMapping.instant(row.get("owner_deletion_at", OffsetDateTime.class));
        String reason = row.get("account_reason", String.class);
        if (own != null) {
            return new SpaceDeletion(account != null && account.isBefore(own) ? account : own, SpaceDeletion.Reason.SPACE);
        }
        return account == null || reason == null ? null : new SpaceDeletion(account, SpaceDeletion.Reason.valueOf(reason));
    }
}
