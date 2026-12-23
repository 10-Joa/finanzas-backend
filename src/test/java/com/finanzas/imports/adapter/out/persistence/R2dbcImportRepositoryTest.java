package com.finanzas.imports.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.imports.domain.ImportBatch;
import com.finanzas.imports.domain.ImportRow;
import com.finanzas.imports.domain.ImportStatus;
import com.finanzas.imports.domain.RowStatus;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.PostgresDatabase;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.core.DatabaseClient;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.json.JsonMapper;

@Testcontainers(disabledWithoutDocker = true)
class R2dbcImportRepositoryTest {

    private static final DatabaseClient DB = PostgresDatabase.client();

    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final WorkspaceId other = new WorkspaceId(UUID.randomUUID());
    private final UserId user = new UserId(UUID.randomUUID());

    private static void sql(String statement) {
        DB.sql(statement).fetch().rowsUpdated().block();
    }

    @BeforeEach
    void seed() {
        for (WorkspaceId w : List.of(ws, other)) {
            sql("INSERT INTO workspaces (id, name, base_currency, timezone) VALUES ('" + w.value() + "', 'Hogar', 'PEN', 'America/Lima')");
        }
        sql("INSERT INTO users (id, email, password_hash, name) VALUES ('" + user.value() + "', '" + user.value() + "@correo.com', 'h', 'Ana')");
    }

    private final R2dbcImportRepository repository = new R2dbcImportRepository(DB, new JsonMapper());

    private final List<ImportRow> rows = List.of(
            new ImportRow(1, Map.of("note", "Pan \"de\" molde, {ñ} \\ 'x'", "amount", "5"), RowStatus.OK, null, null),
            ImportRow.error(2, Map.of(), "Falta la fecha"), new ImportRow(3, Map.of("a", "1"), RowStatus.DUPLICATE, null, null));

    private ImportBatch saved() {
        ImportBatch batch = ImportBatch.previewed(ws, "a.csv", user, rows);
        repository.save(batch, rows).block();
        return batch;
    }

    @Test
    void guarda_y_lee_el_lote_con_sus_filas_en_orden() {
        ImportBatch batch = saved();
        assertThat(repository.findById(ws, batch.id()).block()).isEqualTo(batch);
        assertThat(repository.findByIdForUpdate(ws, batch.id()).block()).isEqualTo(batch);
        assertThat(repository.findRows(ws, batch.id()).collectList().block()).isEqualTo(rows);
    }

    @Test
    void otro_espacio_no_lo_ve_ni_lo_cambia() {
        ImportBatch batch = saved();
        assertThat(repository.findById(other, batch.id()).block()).isNull();
        assertThat(repository.findByIdForUpdate(other, batch.id()).block()).isNull();
        assertThat(repository.findRows(other, batch.id()).collectList().block()).isEmpty();
        ImportBatch foreign = new ImportBatch(batch.id(), other, ImportStatus.UNDONE, "a.csv", user, 0, 0, 0, 0);
        repository.updateStatus(foreign).block();
        repository.updateRows(foreign, List.of(ImportRow.error(1, Map.of(), "x"))).block();
        assertThat(repository.findById(ws, batch.id()).block()).isEqualTo(batch);
    }

    @Test
    void actualiza_el_estado_de_las_filas_y_del_lote() {
        ImportBatch batch = saved();
        sql("INSERT INTO accounts (id, workspace_id, name, type, currency) VALUES ('" + batch.id() + "', '" + ws.value() + "', 'Caja', 'CASH', 'PEN')");
        UUID tx = UUID.randomUUID();
        sql("INSERT INTO categories (id, workspace_id, name, kind) VALUES ('" + batch.id() + "', '" + ws.value() + "', 'Comida', 'EXPENSE')");
        sql("INSERT INTO transactions (id, workspace_id, created_by, type, date, amount, account_id, category_id) VALUES ('" + tx + "', '"
                + ws.value() + "', '" + user.value() + "', 'EXPENSE', '2026-12-01', 5, '" + batch.id() + "', '" + batch.id() + "')");
        List<ImportRow> done = List.of(rows.get(0).imported(tx), ImportRow.error(3, rows.get(2).data(), "Cambió"));
        ImportBatch confirmed = batch.confirmed(List.of(done.get(0), rows.get(1), done.get(1)));
        repository.updateRows(confirmed, done).block();
        repository.updateStatus(confirmed).block();
        assertThat(repository.findById(ws, batch.id()).block()).isEqualTo(confirmed);
        assertThat(repository.findRows(ws, batch.id()).collectList().block()).containsExactly(done.get(0), rows.get(1), done.get(1));

        assertThat(repository.createdByUndone(ws, tx).block()).isFalse();
        repository.updateStatus(confirmed.undone()).block();
        assertThat(repository.createdByUndone(ws, tx).block()).isTrue();
        assertThat(repository.createdByUndone(other, tx).block()).isFalse();
    }

    @Test
    void la_limpieza_solo_borra_los_no_confirmados_antiguos() {
        ImportBatch old = saved();
        ImportBatch kept = saved();
        ImportBatch recent = saved();
        sql("UPDATE import_batches SET created_at = now() - interval '40 days' WHERE id IN ('" + old.id() + "', '" + kept.id() + "')");
        sql("UPDATE import_batches SET status = 'CONFIRMED' WHERE id = '" + kept.id() + "'");
        repository.deleteUnconfirmed(Instant.now().minus(Duration.ofDays(30))).block();
        assertThat(repository.findById(ws, old.id()).block()).isNull();
        assertThat(repository.findById(ws, kept.id()).block()).isNotNull();
        assertThat(repository.findById(ws, recent.id()).block()).isNotNull();
    }
}
