package com.finanzas.imports.adapter.out.persistence;

import com.finanzas.imports.application.port.out.ImportRepository;
import com.finanzas.imports.domain.ImportBatch;
import com.finanzas.imports.domain.ImportRow;
import com.finanzas.imports.domain.ImportStatus;
import com.finanzas.imports.domain.RowStatus;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.Readable;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Adaptador de salida: lotes y filas en PostgreSQL. Las filas se escriben todas en una sola sentencia. */
@Repository
class R2dbcImportRepository implements ImportRepository {

    private static final String SELECT = "SELECT b.id, b.workspace_id, b.status, b.file_name, b.created_by, "
            + "(SELECT count(*) FROM import_rows r WHERE r.batch_id = b.id) AS total, "
            + "(SELECT count(*) FROM import_rows r WHERE r.batch_id = b.id AND r.status IN ('OK', 'IMPORTED')) AS ok, "
            + "(SELECT count(*) FROM import_rows r WHERE r.batch_id = b.id AND r.status = 'DUPLICATE') AS duplicate, "
            + "(SELECT count(*) FROM import_rows r WHERE r.batch_id = b.id AND r.status = 'ERROR') AS error "
            + "FROM import_batches b WHERE b.workspace_id = :ws AND b.id = :id";
    private static final TypeReference<LinkedHashMap<String, String>> DATA = new TypeReference<>() {
    };

    private final DatabaseClient db;
    private final JsonMapper json;

    R2dbcImportRepository(DatabaseClient db, JsonMapper json) {
        this.db = db;
        this.json = json;
    }

    @Override
    public Mono<Void> save(ImportBatch batch, List<ImportRow> rows) {
        Mono<Long> header = db.sql("INSERT INTO import_batches (id, workspace_id, status, file_name, created_by) "
                        + "VALUES (:id, :ws, :status, :name, :user)")
                .bind("id", batch.id())
                .bind("ws", batch.workspaceId().value())
                .bind("status", batch.status().name())
                .bind("name", batch.fileName())
                .bind("user", batch.createdBy().value())
                .fetch().rowsUpdated();
        Mono<Long> lines = db.sql("INSERT INTO import_rows (workspace_id, batch_id, row_index, raw_data, status, error) "
                        + "SELECT :ws, :batch, r.i, CAST(r.data AS jsonb), r.status, nullif(r.error, '') "
                        + "FROM unnest(CAST(:indexes AS int[]), CAST(:data AS text[]), CAST(:statuses AS text[]), CAST(:errors AS text[])) "
                        + "AS r(i, data, status, error)")
                .bind("ws", batch.workspaceId().value())
                .bind("batch", batch.id())
                .bind("indexes", indexes(rows))
                .bind("data", rows.stream().map(r -> json.writeValueAsString(r.data())).toArray(String[]::new))
                .bind("statuses", statuses(rows))
                .bind("errors", errors(rows))
                .fetch().rowsUpdated();
        return header.then(lines).then();
    }

    @Override
    public Mono<ImportBatch> findById(WorkspaceId workspaceId, UUID id) {
        return find(workspaceId, id);
    }

    @Override
    public Mono<ImportBatch> findByIdForUpdate(WorkspaceId workspaceId, UUID id) {
        return db.sql("SELECT id FROM import_batches WHERE workspace_id = :ws AND id = :id FOR UPDATE")
                .bind("ws", workspaceId.value())
                .bind("id", id)
                .map(row -> row.get("id", UUID.class)).one()
                .flatMap(locked -> find(workspaceId, id));   // otra lectura: ve lo que dejó quien tenía el bloqueo
    }

    private Mono<ImportBatch> find(WorkspaceId workspaceId, UUID id) {
        return db.sql(SELECT)
                .bind("ws", workspaceId.value())
                .bind("id", id)
                .map(row -> new ImportBatch(row.get("id", UUID.class), new WorkspaceId(row.get("workspace_id", UUID.class)),
                        ImportStatus.valueOf(row.get("status", String.class)), row.get("file_name", String.class),
                        new UserId(row.get("created_by", UUID.class)), count(row, "total"), count(row, "ok"),
                        count(row, "duplicate"), count(row, "error")))
                .one();
    }

    @Override
    public Flux<ImportRow> findRows(WorkspaceId workspaceId, UUID batchId) {
        return db.sql("SELECT row_index, raw_data::text AS data, status, error, transaction_id FROM import_rows "
                        + "WHERE workspace_id = :ws AND batch_id = :batch ORDER BY row_index")
                .bind("ws", workspaceId.value())
                .bind("batch", batchId)
                .map(row -> new ImportRow(row.get("row_index", Integer.class), json.readValue(row.get("data", String.class), DATA),
                        RowStatus.valueOf(row.get("status", String.class)), row.get("error", String.class),
                        row.get("transaction_id", UUID.class)))
                .all();
    }

    @Override
    public Mono<Void> updateStatus(ImportBatch batch) {
        return db.sql("UPDATE import_batches SET status = :status WHERE workspace_id = :ws AND id = :id")
                .bind("status", batch.status().name())
                .bind("ws", batch.workspaceId().value())
                .bind("id", batch.id())
                .fetch().rowsUpdated().then();
    }

    @Override
    public Mono<Void> updateRows(ImportBatch batch, List<ImportRow> rows) {
        if (rows.isEmpty()) {
            return Mono.empty();
        }
        return db.sql("UPDATE import_rows t SET status = r.status, error = nullif(r.error, ''), "
                        + "transaction_id = CAST(nullif(r.tx, '') AS uuid) "
                        + "FROM unnest(CAST(:indexes AS int[]), CAST(:statuses AS text[]), CAST(:errors AS text[]), CAST(:txs AS text[])) "
                        + "AS r(i, status, error, tx) WHERE t.workspace_id = :ws AND t.batch_id = :batch AND t.row_index = r.i")
                .bind("indexes", indexes(rows))
                .bind("statuses", statuses(rows))
                .bind("errors", errors(rows))
                .bind("txs", rows.stream().map(r -> r.transactionId() == null ? "" : r.transactionId().toString()).toArray(String[]::new))
                .bind("ws", batch.workspaceId().value())
                .bind("batch", batch.id())
                .fetch().rowsUpdated().then();
    }

    @Override
    public Mono<Boolean> createdByUndone(WorkspaceId workspaceId, UUID transactionId) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM import_rows r JOIN import_batches b ON b.id = r.batch_id "
                        + "WHERE r.workspace_id = :ws AND r.transaction_id = :tx AND b.status = 'UNDONE') AS found")
                .bind("ws", workspaceId.value())
                .bind("tx", transactionId)
                .map(row -> row.get("found", Boolean.class)).one();
    }

    @Override
    public Mono<Long> deleteUnconfirmed(Instant before) {
        return db.sql("DELETE FROM import_batches WHERE status = 'PREVIEWED' AND created_at < :before")
                .bind("before", before.atOffset(ZoneOffset.UTC))
                .fetch().rowsUpdated();
    }

    private static Integer[] indexes(List<ImportRow> rows) {
        return rows.stream().map(ImportRow::index).toArray(Integer[]::new);
    }

    private static String[] statuses(List<ImportRow> rows) {
        return rows.stream().map(r -> r.status().name()).toArray(String[]::new);
    }

    private static String[] errors(List<ImportRow> rows) {
        return rows.stream().map(r -> r.error() == null ? "" : r.error()).toArray(String[]::new);
    }

    private static int count(Readable row, String name) {
        return row.get(name, Long.class).intValue();
    }
}
