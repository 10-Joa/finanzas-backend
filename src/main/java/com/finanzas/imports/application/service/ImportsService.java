package com.finanzas.imports.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.imports.application.port.in.CleanUpImportsUseCase;
import com.finanzas.imports.application.port.in.ImportPreview;
import com.finanzas.imports.application.port.in.ImportsUseCase;
import com.finanzas.imports.application.port.in.UploadedFile;
import com.finanzas.imports.application.port.out.ImportParser;
import com.finanzas.imports.application.port.out.ImportRepository;
import com.finanzas.imports.domain.ImportBatch;
import com.finanzas.imports.domain.ImportColumn;
import com.finanzas.imports.domain.ImportRow;
import com.finanzas.imports.domain.ImportStatus;
import com.finanzas.imports.domain.RowStatus;
import com.finanzas.imports.domain.RowValues;
import com.finanzas.imports.domain.SourceTable;
import com.finanzas.ledger.api.LedgerCatalog;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.TransactionImporter;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Service
class ImportsService implements ImportsUseCase, CleanUpImportsUseCase {

    private static final Logger log = LoggerFactory.getLogger(ImportsService.class);
    private static final Duration KEEP_UNCONFIRMED = Duration.ofDays(30);

    private final ImportRepository imports;
    private final ImportParser parser;
    private final LedgerCatalog catalog;
    private final TransactionImporter importer;
    private final TransactionRunner tx;
    private final ChangeLog changes;
    private final Clock clock;

    ImportsService(ImportRepository imports, ImportParser parser, LedgerCatalog catalog, TransactionImporter importer,
                   TransactionRunner tx, ChangeLog changes, Clock clock) {
        this.imports = imports;
        this.parser = parser;
        this.catalog = catalog;
        this.importer = importer;
        this.tx = tx;
        this.changes = changes;
        this.clock = clock;
    }

    /** Leer el archivo es trabajo de CPU: corre fuera de los hilos que atienden peticiones. */
    @Override
    public Mono<ImportBatch> upload(WorkspaceAccess access, Mono<UploadedFile> file) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return file.switchIfEmpty(Mono.error(() -> new ValidationException("file", "Falta el archivo")))
                    .flatMap(uploaded -> Mono.fromCallable(() -> parser.parse(uploaded.content()))
                            .subscribeOn(Schedulers.boundedElastic())
                            .flatMap(table -> analyze(access, table))
                            .flatMap(rows -> {
                                ImportBatch batch = ImportBatch.previewed(access.workspaceId(), uploaded.name(), access.userId(), rows);
                                return tx.inTransaction(imports.save(batch, rows)).thenReturn(batch);
                            }));
        }).doOnSuccess(batch -> log.info("Archivo analizado user={} workspace={} lote={} filas={} válidas={}",
                access.userId().value(), access.workspaceId().value(), batch.id(), batch.totalRows(), batch.okRows()));
    }

    @Override
    public Mono<ImportPreview> preview(WorkspaceAccess access, UUID batchId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return imports.findById(access.workspaceId(), batchId).switchIfEmpty(notFound())
                    .flatMap(batch -> imports.findRows(access.workspaceId(), batchId).collectList()
                            .map(rows -> new ImportPreview(batch, rows)));
        });
    }

    /**
     * Desde la previsualización pudo cambiar algo (se archivó una cuenta, se registró uno de los movimientos), así que las
     * filas se vuelven a comprobar: las que ya no valen quedan con su motivo y las demás se importan.
     */
    @Override
    public Mono<ImportBatch> confirm(WorkspaceAccess access, UUID batchId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId ws = access.workspaceId();
            return tx.inTransaction(imports.findByIdForUpdate(ws, batchId).switchIfEmpty(notFound())
                    .flatMap(batch -> {
                        batch.confirmed(List.of());   // comprueba el estado antes de trabajar
                        return imports.findRows(ws, batchId).collectList().flatMap(all -> {
                            List<ImportRow> pending = all.stream().filter(ImportRow::isValid).toList();
                            return check(access, pending).flatMap(checked -> register(access, checked)).flatMap(done -> {
                                List<ImportRow> rows = new ArrayList<>(all.stream().filter(r -> !r.isValid()).toList());
                                rows.addAll(done);
                                ImportBatch confirmed = batch.confirmed(rows);
                                return imports.updateRows(confirmed, done)
                                        .then(Mono.defer(() -> imports.updateStatus(confirmed)))
                                        .then(Mono.defer(() -> announce(access, confirmed, "CONFIRM")))
                                        .thenReturn(confirmed);
                            });
                        });
                    }));
        }).doOnSuccess(batch -> log.info("Importación confirmada user={} workspace={} lote={} movimientos={}",
                access.userId().value(), access.workspaceId().value(), batchId, batch.okRows()));
    }

    @Override
    public Mono<Void> undo(WorkspaceAccess access, UUID batchId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId ws = access.workspaceId();
            return tx.inTransaction(imports.findByIdForUpdate(ws, batchId).switchIfEmpty(notFound())
                    .flatMap(batch -> {
                        ImportBatch undone = batch.undone();
                        return imports.findRows(ws, batchId).mapNotNull(ImportRow::transactionId).collectList()
                                .flatMap(ids -> importer.delete(access, ids))
                                .then(Mono.defer(() -> imports.updateStatus(undone)))
                                .then(Mono.defer(() -> batch.status() == ImportStatus.CONFIRMED
                                        ? announce(access, undone, "UNDO") : Mono.empty()));
                    }));
        }).doOnSuccess(done -> log.info("Importación deshecha user={} workspace={} lote={}",
                access.userId().value(), access.workspaceId().value(), batchId));
    }

    @Override
    public Mono<Long> cleanUp() {
        return Mono.defer(() -> imports.deleteUnconfirmed(clock.instant().minus(KEEP_UNCONFIRMED)));
    }

    private Mono<List<ImportRow>> analyze(WorkspaceAccess access, SourceTable table) {
        Map<Integer, ImportColumn> columns = ImportColumn.locate(table.header());
        List<ImportRow> rows = new ArrayList<>();
        for (List<String> cells : table.rows()) {
            Map<String, String> data = new LinkedHashMap<>();
            columns.forEach((position, column) -> {
                if (position < cells.size() && !cells.get(position).isBlank()) {
                    String value = cells.get(position);
                    data.put(column.key(), table.excelDates() && column == ImportColumn.DATE ? RowValues.fromExcelDate(value) : value);
                }
            });
            rows.add(new ImportRow(rows.size() + 1, data, RowStatus.OK, null, null));
        }
        if (rows.isEmpty()) {
            return Mono.error(new ValidationException("file", "El archivo no tiene movimientos"));
        }
        return check(access, rows);
    }

    /** Cada fila por separado: el error de una no afecta a las demás. */
    private Mono<List<ImportRow>> check(WorkspaceAccess access, List<ImportRow> rows) {
        return interpreter(access).flatMap(interpreter -> {
            List<ImportRow> result = new ArrayList<>(rows);
            List<Integer> positions = new ArrayList<>();
            List<NewTransaction> movements = new ArrayList<>();
            for (int i = 0; i < rows.size(); i++) {
                ImportRow row = rows.get(i);
                try {
                    movements.add(interpreter.interpret(row.data()));
                    positions.add(i);
                } catch (ValidationException e) {
                    result.set(i, ImportRow.error(row.index(), row.data(), e.getMessage()));
                }
            }
            return importer.check(access, movements).map(checks -> {
                for (int k = 0; k < checks.size(); k++) {
                    ImportRow row = rows.get(positions.get(k));
                    TransactionImporter.Check check = checks.get(k);
                    if (check.error() != null) {
                        result.set(positions.get(k), ImportRow.error(row.index(), row.data(), check.error()));
                    } else if (check.duplicate()) {
                        result.set(positions.get(k), new ImportRow(row.index(), row.data(), RowStatus.DUPLICATE, null, null));
                    }
                }
                return result;
            });
        });
    }

    private Mono<List<ImportRow>> register(WorkspaceAccess access, List<ImportRow> checked) {
        List<ImportRow> valid = checked.stream().filter(ImportRow::isValid).toList();
        return interpreter(access)
                .flatMap(interpreter -> importer.register(access, valid.stream().map(r -> interpreter.interpret(r.data())).toList()))
                .map(ids -> {
                    List<ImportRow> done = new ArrayList<>(checked.stream().filter(r -> !r.isValid()).toList());
                    for (int i = 0; i < valid.size(); i++) {
                        done.add(valid.get(i).imported(ids.get(i)));
                    }
                    return done;
                });
    }

    private Mono<RowInterpreter> interpreter(WorkspaceAccess access) {
        return catalog.accounts(access).collectList().flatMap(accounts -> catalog.categories(access).collectList()
                .map(categories -> new RowInterpreter(accounts, categories)));
    }

    /** Una entrada por lote y no una por movimiento: el historial no se llena con miles de filas iguales. */
    private Mono<Void> announce(WorkspaceAccess access, ImportBatch batch, String action) {
        return changes.record(access.workspaceId(), access.userId(), "import", batch.id(), action,
                Map.of("fileName", Map.of("after", batch.fileName()), "transactions", Map.of("after", batch.okRows())));
    }

    private static <T> Mono<T> notFound() {
        return Mono.error(() -> new NotFoundException("El lote de importación"));
    }
}
