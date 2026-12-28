package com.finanzas.backups.application.service;

import com.finanzas.backups.application.port.out.BackupFiles;
import com.finanzas.backups.application.port.out.BackupStore;
import com.finanzas.backups.domain.Backup;
import com.finanzas.backups.domain.BackupTable;
import com.finanzas.identity.api.WorkspaceAccess;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Una carga en curso: junta las filas seguidas de una misma tabla y las guarda por grupos. Las líneas llegan de una en una. */
final class BackupLoad {

    private final WorkspaceAccess access;
    private final BackupStore store;
    private final BackupFiles files;
    private List<Map<String, Object>> pending = new ArrayList<>();
    private final LocalDate today;
    private final Map<BackupTable, Integer> read = new EnumMap<>(BackupTable.class);
    private final Map<BackupTable, Integer> live = new EnumMap<>(BackupTable.class);
    /** Cuántas cuotas tiene cada plan, por su id nuevo. */
    private final Map<Object, Integer> plans = new HashMap<>();
    private BackupTable table;
    private long rows;
    private boolean ended;

    BackupLoad(WorkspaceAccess access, BackupStore store, BackupFiles files, LocalDate today) {
        this.today = today;
        this.access = access;
        this.store = store;
        this.files = files;
    }

    Mono<Void> add(String text) {
        if (ended) {
            throw Backup.invalid("tiene datos después del final");
        }
        Map<String, Object> line = files.read(text);
        if (line.containsKey("end")) {
            ended = true;
            if (!(line.get("end") instanceof Number total) || total.longValue() != rows) {
                throw Backup.invalid("está incompleta. Descárgala otra vez");
            }
            return Mono.empty();
        }
        BackupTable next = BackupTable.named(line.get("table"));
        if (!(line.get("row") instanceof Map<?, ?> row) || next != BackupTable.ASSET_CONTENTS && text.length() > Backup.MAX_ROW_CHARS) {
            throw Backup.invalid("tiene una línea que no es válida");
        }
        Mono<Void> save = next != table || pending.size() >= next.rowsAtOnce() ? flush() : Mono.empty();
        table = next;
        Map<String, Object> accepted = next.accept(row, this::newId, today);
        check(next, accepted);
        pending.add(accepted);
        rows++;
        return save;
    }

    private void check(BackupTable next, Map<String, Object> row) {
        int living = row.get("deleted_at") == null ? 1 : 0;
        if (read.merge(next, 1, Integer::sum) > next.maxRows() || live.merge(next, living, Integer::sum) > next.maxLiveRows()) {
            throw Backup.invalid("tiene demasiados datos (" + next.table() + ")");
        }
        if (next == BackupTable.INSTALLMENT_PLANS) {
            plans.put(row.get("id"), ((Number) row.get("installments_count")).intValue());
        } else if (next == BackupTable.INSTALLMENTS) {
            next.whole(row, "number", plans.getOrDefault(row.get("plan_id"), 0));
        }
    }

    Mono<Void> finish() {
        if (!ended) {
            throw Backup.invalid("está incompleta. Descárgala otra vez");
        }
        return flush();
    }

    private Mono<Void> flush() {
        if (pending.isEmpty()) {
            return Mono.empty();
        }
        List<Map<String, Object>> batch = pending;
        pending = new ArrayList<>();
        return store.save(access, table, batch);
    }

    /** Sale del espacio nuevo y del id viejo: las referencias siguen uniendo las mismas filas sin guardar una lista. */
    private UUID newId(UUID old) {
        return UUID.nameUUIDFromBytes((access.workspaceId().value() + "|" + old).getBytes(StandardCharsets.UTF_8));
    }
}
