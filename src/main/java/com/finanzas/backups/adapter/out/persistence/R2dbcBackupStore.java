package com.finanzas.backups.adapter.out.persistence;

import com.finanzas.backups.application.port.out.BackupStore;
import com.finanzas.backups.domain.Backup;
import com.finanzas.backups.domain.BackupTable;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.R2dbcException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Los nombres de tablas y columnas salen de {@link BackupTable}, nunca del archivo. Las filas entran como un solo parámetro
 * JSON, y el espacio y la persona los pone el servidor.
 */
@Repository
class R2dbcBackupStore implements BackupStore {

    private static final Logger log = LoggerFactory.getLogger(R2dbcBackupStore.class);
    private static final Set<BackupTable> WITH_AUTHOR = Set.of(BackupTable.TRANSACTIONS, BackupTable.SAVINGS_CONTRIBUTIONS);

    private static final String DESCRIBE = """
            SELECT json_build_object(
              'workspace', json_build_object('name', w.name, 'baseCurrency', w.base_currency, 'timezone', w.timezone,
                'weekStartsOn', w.week_starts_on, 'cardAccountingMode', w.card_accounting_mode, 'enabledModules', w.enabled_modules),
              'counts', json_build_object(
                'accounts', (SELECT count(*) FROM accounts x WHERE x.workspace_id = w.id AND x.deleted_at IS NULL),
                'transactions', (SELECT count(*) FROM transactions x WHERE x.workspace_id = w.id AND x.deleted_at IS NULL),
                'installmentPlans', (SELECT count(*) FROM installment_plans x WHERE x.workspace_id = w.id AND x.deleted_at IS NULL),
                'recurringRules', (SELECT count(*) FROM recurring_rules x WHERE x.workspace_id = w.id AND x.deleted_at IS NULL),
                'goals', (SELECT count(*) FROM savings_goals x WHERE x.workspace_id = w.id AND x.deleted_at IS NULL),
                'projects', (SELECT count(*) FROM projects x WHERE x.workspace_id = w.id AND x.deleted_at IS NULL)))::text AS data
            FROM workspaces w WHERE w.id = :ws""";

    private final DatabaseClient db;
    private final JsonMapper json;

    R2dbcBackupStore(DatabaseClient db, JsonMapper json) {
        this.db = db;
        this.json = json;
    }

    @Override
    public Mono<Void> freeze() {
        return db.sql("SET TRANSACTION ISOLATION LEVEL REPEATABLE READ, READ ONLY").then()
                .then(Mono.defer(() -> db.sql("SET LOCAL statement_timeout = '5min'").then()));   // una tabla grande tarda más que una consulta normal
    }

    @Override
    public Mono<Map<String, Object>> describe(WorkspaceId workspaceId) {
        return db.sql(DESCRIBE).bind("ws", workspaceId.value())
                .map(row -> json.readValue(row.get("data", String.class), new TypeReference<Map<String, Object>>() { }))
                .one();
    }

    @Override
    public Flux<String> rows(WorkspaceId workspaceId, BackupTable table) {
        String columns = table.columns().stream()
                // encode() corta las líneas cada 76 letras
                .map(column -> isPhoto(table, column) ? "translate(encode(content, 'base64'), E'\\n', '') AS content" : column)
                .collect(Collectors.joining(", "));
        String order = switch (table) {
            case CATEGORIES -> "parent_id NULLS FIRST, created_at, id";   // la madre antes que sus subcategorías
            case ACCOUNTS -> "main_card_id NULLS FIRST, created_at, id";   // la tarjeta antes que su segunda moneda
            case ASSET_CONTENTS -> "asset_id";
            default -> "created_at, id";
        };
        return db.sql("SELECT json_strip_nulls(row_to_json(r))::text AS data FROM (SELECT " + columns + " FROM " + table.table()
                        + " WHERE workspace_id = :ws ORDER BY " + order + ") r")
                .filter(statement -> statement.fetchSize(table.rowsAtOnce()))
                .bind("ws", workspaceId.value())
                .map(row -> row.get("data", String.class))
                .all();
    }

    @Override
    public Mono<Void> save(WorkspaceAccess access, BackupTable table, List<Map<String, Object>> rows) {
        boolean author = WITH_AUTHOR.contains(table);
        String names = String.join(", ", table.columns());
        String values = table.columns().stream()
                .map(column -> isPhoto(table, column) ? "decode(r.content, 'base64')" : "r." + column)
                .collect(Collectors.joining(", "));
        // La columna de la foto es binaria: su texto no se puede leer con el tipo de la tabla
        String source = table == BackupTable.ASSET_CONTENTS
                ? "jsonb_to_recordset(CAST(:rows AS jsonb)) AS r(asset_id uuid, content text)"
                : "jsonb_populate_recordset(CAST(NULL AS " + table.table() + "), CAST(:rows AS jsonb)) r";
        GenericExecuteSpec insert = db.sql("INSERT INTO " + table.table() + " (workspace_id, " + (author ? "created_by, " : "") + names
                        + ") SELECT :ws, " + (author ? ":author, " : "") + values + " FROM " + source)
                .bind("ws", access.workspaceId().value())
                .bind("rows", json.writeValueAsString(rows));
        if (author) {
            insert = insert.bind("author", access.userId().value());
        }
        return insert.fetch().rowsUpdated()
                .onErrorMap(R2dbcBackupStore::isRejected, error -> {
                    log.warn("La base rechazó una copia tabla={} motivo={}", table.table(), error.getClass().getSimpleName());
                    return Backup.invalid("tiene datos que no son válidos (" + table.table() + ")");
                })
                .then();
    }

    private static boolean isPhoto(BackupTable table, String column) {
        return table == BackupTable.ASSET_CONTENTS && column.equals("content");
    }

    /** PostgreSQL, clases 22 (un valor imposible) y 23 (una restricción que no se cumple). */
    private static boolean isRejected(Throwable error) {
        for (Throwable e = error; e != null; e = e.getCause()) {
            if (e instanceof R2dbcException r2dbc && r2dbc.getSqlState() != null
                    && (r2dbc.getSqlState().startsWith("22") || r2dbc.getSqlState().startsWith("23"))) {
                return true;
            }
        }
        return false;
    }
}
