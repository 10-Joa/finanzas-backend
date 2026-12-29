package com.finanzas.imports.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.support.Expect;
import com.finanzas.identity.support.PassThroughTransactionRunner;
import com.finanzas.identity.support.RecordingEventPublisher;
import com.finanzas.identity.support.TestClock;
import com.finanzas.imports.adapter.in.web.dto.ImportPreviewResponse;
import com.finanzas.imports.application.port.in.UploadedFile;
import com.finanzas.imports.application.port.out.ImportRepository;
import com.finanzas.imports.domain.ImportBatch;
import com.finanzas.imports.domain.ImportRow;
import com.finanzas.imports.domain.ImportStatus;
import com.finanzas.imports.domain.RowStatus;
import com.finanzas.imports.domain.SourceTable;
import com.finanzas.ledger.api.AccountName;
import com.finanzas.ledger.api.CategoryInfo;
import com.finanzas.ledger.api.LedgerCatalog;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.TransactionImporter;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.Language;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.TooManyRequestsException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.AlwaysVerified;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class ImportsServiceTest {

    private static final AccountName CASH = new AccountName(UUID.randomUUID(), "Mi efectivo", "Mi efectivo", "Mi efectivo", Currency.getInstance("PEN"), false);
    private static final AccountName USD = new AccountName(UUID.randomUUID(), "Ahorros USD", "Ahorros USD", "Ahorros USD", Currency.getInstance("USD"), false);
    private static final AccountName SAVINGS = new AccountName(UUID.randomUUID(), "Interbank", "Interbank (Cuenta de ahorro PEN)", "Interbank (Savings account PEN)", Currency.getInstance("PEN"), false);
    private static final AccountName CARD = new AccountName(UUID.randomUUID(), "Interbank", "Interbank (Tarjeta de crédito PEN)", "Interbank (Credit card PEN)", Currency.getInstance("PEN"), false);
    private static final AccountName DOLLARS = new AccountName(UUID.randomUUID(), "Interbank", "Interbank (Cuenta de ahorro USD)", "Interbank (Savings account USD)", Currency.getInstance("USD"), false);
    private static final AccountName OLD = new AccountName(UUID.randomUUID(), "Vieja", "Vieja", "Vieja", Currency.getInstance("PEN"), true);
    private static final CategoryInfo HOME = new CategoryInfo(UUID.randomUUID(), null, "Hogar", "EXPENSE", false);
    private static final CategoryInfo CAR = new CategoryInfo(UUID.randomUUID(), null, "Auto", "EXPENSE", false);
    private static final CategoryInfo HOME_REPAIR = new CategoryInfo(UUID.randomUUID(), HOME.id(), "Reparación", "EXPENSE", false);
    private static final CategoryInfo CAR_REPAIR = new CategoryInfo(UUID.randomUUID(), CAR.id(), "Reparación", "EXPENSE", false);
    private static final CategoryInfo SALARY = new CategoryInfo(UUID.randomUUID(), null, "Sueldo", "INCOME", false);

    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final WorkspaceAccess editor = new WorkspaceAccess(ws, new UserId(UUID.randomUUID()), WorkspaceRole.EDITOR);
    private final WorkspaceAccess viewer = new WorkspaceAccess(ws, new UserId(UUID.randomUUID()), WorkspaceRole.VIEWER);
    private final Repository repository = new Repository();
    private final Ledger ledger = new Ledger();
    private final RecordingEventPublisher events = new RecordingEventPublisher();
    private final PassThroughTransactionRunner tx = new PassThroughTransactionRunner();
    private final TestClock clock = new TestClock();
    private final List<List<String>> file = new ArrayList<>();
    private boolean excel;
    private final ImportsService service = new ImportsService(repository, content -> new SourceTable(
            List.of("fecha", "tipo", "monto", "cuenta", "categoria", "nota", "moneda", "cuenta destino"), List.copyOf(file), excel),
            ledger, ledger, tx, new ChangeLog(events, tx, clock), clock, new AlwaysVerified());

    /** El libro mayor de mentira: un monto 666 no se puede registrar; lo registrado con la misma nota es duplicado. */
    private static final class Ledger implements LedgerCatalog, TransactionImporter {
        private final Map<UUID, NewTransaction> movements = new LinkedHashMap<>();
        private final Set<String> notes = new HashSet<>();

        @Override
        public Flux<AccountName> accounts(WorkspaceAccess access) {
            return Flux.just(CASH, USD, SAVINGS, CARD, DOLLARS, OLD);
        }

        @Override
        public Flux<CategoryInfo> categories(WorkspaceAccess access) {
            return Flux.just(HOME, CAR, HOME_REPAIR, CAR_REPAIR, SALARY);
        }

        @Override
        public Mono<CategoryInfo> findCategory(WorkspaceAccess access, UUID id) {
            return Mono.empty();
        }

        @Override
        public Mono<List<Check>> check(WorkspaceAccess access, List<NewTransaction> list) {
            return Mono.just(list.stream().map(t -> new Check(t.amount().intValue() == 666 ? "No se puede" : null,
                    t.note() != null && notes.contains(t.note()))).toList());
        }

        @Override
        public Mono<List<UUID>> register(WorkspaceAccess access, List<NewTransaction> list) {
            return Mono.fromSupplier(() -> list.stream().map(t -> {
                UUID id = UUID.randomUUID();
                movements.put(id, t);
                return id;
            }).toList());
        }

        @Override
        public Mono<Void> delete(WorkspaceAccess access, List<UUID> ids) {
            return Mono.fromRunnable(() -> ids.forEach(movements::remove));
        }
    }

    private static final class Repository implements ImportRepository {
        private final Map<UUID, ImportBatch> batches = new HashMap<>();
        private final Map<UUID, Map<Integer, ImportRow>> rows = new HashMap<>();
        private Instant cleanedBefore;

        @Override
        public Mono<Void> save(ImportBatch batch, List<ImportRow> list) {
            batches.put(batch.id(), batch);
            rows.put(batch.id(), new TreeMap<>());
            return updateRows(batch, list);
        }

        @Override
        public Mono<ImportBatch> findById(WorkspaceId w, UUID id) {
            return Mono.justOrEmpty(batches.get(id)).filter(b -> b.workspaceId().equals(w));
        }

        @Override
        public Mono<ImportBatch> findByIdForUpdate(WorkspaceId w, UUID id) {
            return findById(w, id);
        }

        @Override
        public Flux<ImportRow> findRows(WorkspaceId w, UUID id) {
            return Flux.defer(() -> Flux.fromIterable(List.copyOf(rows.get(id).values())));
        }

        @Override
        public Mono<Void> updateStatus(ImportBatch batch) {
            return Mono.fromRunnable(() -> batches.put(batch.id(), batch));
        }

        @Override
        public Mono<Void> updateRows(ImportBatch batch, List<ImportRow> list) {
            list.forEach(r -> rows.get(batch.id()).put(r.index(), r));
            return Mono.empty();
        }

        @Override
        public Mono<Boolean> createdByUndone(WorkspaceId w, UUID transactionId) {
            return Mono.just(false);
        }

        @Override
        public Mono<Long> deleteUnconfirmed(Instant before) {
            cleanedBefore = before;
            return Mono.just(3L);
        }
    }

    private void line(String... cells) {
        file.add(List.of(cells));
    }

    private void expense(String amount, String note) {
        line("2026-12-01", "Egreso", amount, "mi EFECTIVO", "hogar", note);
    }

    private ImportBatch upload() {
        return service.upload(editor, Mono.just(new UploadedFile("a.csv", Mono.just(new byte[0])))).block();
    }

    private List<ImportRow> rows(ImportBatch batch) {
        return service.preview(viewer, batch.id()).block().rows();
    }

    @Test
    void limita_cuantas_se_suben_y_cuanto_se_guarda() {
        expense("36", "n".repeat(5000));
        assertThat(rows(upload()).getFirst().data().get("note")).hasSize(SourceTable.MAX_CELL_CHARS);
        file.clear();
        for (int i = 0; i < SourceTable.MAX_ROWS; i++) {
            expense("36", "n".repeat(SourceTable.MAX_CELL_CHARS));
        }
        assertThat(Expect.thrown(BusinessRuleException.class, this::upload).code()).isEqualTo("FILE_TOO_LARGE");
        file.clear();
        expense("36", "Pan");
        for (int i = 0; i < 18; i++) {
            upload();
        }
        Expect.thrown(TooManyRequestsException.class, this::upload);
        clock.advance(Duration.ofMinutes(10));
        upload();
    }

    @Test
    void solo_unos_pocos_archivos_en_memoria_a_la_vez_y_el_turno_siempre_se_devuelve() {
        expense("36", "Pan");
        Mono<UploadedFile> endless = Mono.just(new UploadedFile("a.csv", Mono.never()));
        List<Disposable> busy = new ArrayList<>();
        for (int i = 0; i < ImportsService.MAX_IN_MEMORY; i++) {
            busy.add(service.upload(someone(), endless).subscribe());
        }
        AtomicBoolean loaded = new AtomicBoolean();
        Mono<UploadedFile> extra = Mono.just(new UploadedFile("b.csv", Mono.fromSupplier(() -> {
            loaded.set(true);
            return new byte[0];
        })));
        Expect.thrown(TooManyRequestsException.class, () -> service.upload(someone(), extra).block());
        assertThat(loaded).isFalse();

        busy.forEach(Disposable::dispose);   // se cortó la conexión
        for (int i = 0; i < ImportsService.MAX_IN_MEMORY + 1; i++) {
            Expect.thrown(IllegalStateException.class, () -> service.upload(someone(),
                    Mono.just(new UploadedFile("a.csv", Mono.error(new IllegalStateException("ilegible"))))).block());
        }
        for (int i = 0; i < ImportsService.MAX_IN_MEMORY + 1; i++) {
            upload();
        }
    }

    private WorkspaceAccess someone() {
        return new WorkspaceAccess(ws, new UserId(UUID.randomUUID()), WorkspaceRole.EDITOR);
    }

    @Test
    void al_subir_analiza_y_no_crea_nada() {
        ledger.notes.add("ya está");
        expense("36", "Pan");
        expense("36", "ya está");
        expense("666", "x");
        expense("abc", "x");
        ImportBatch batch = upload();
        assertThat(List.of(batch.totalRows(), batch.okRows(), batch.duplicateRows(), batch.errorRows())).containsExactly(4, 1, 1, 2);
        assertThat(rows(batch)).extracting(ImportRow::status)
                .containsExactly(RowStatus.OK, RowStatus.DUPLICATE, RowStatus.ERROR, RowStatus.ERROR);
        assertThat(rows(batch)).extracting(ImportRow::error).containsExactly(null, null, "No se puede", "Número inválido: «abc»");
        assertThat(rows(batch).getFirst().data()).containsEntry("date", "2026-12-01").containsEntry("note", "Pan").doesNotContainKey("currency");
        assertThat(ledger.movements).isEmpty();
        assertThat(events.published()).isEmpty();
    }

    @Test
    void cada_fila_explica_su_error() {
        line("2026-12-01", "Egreso", "1", "No existe", "Hogar");
        line("2026-12-01", "Egreso", "1", "Vieja", "Hogar");
        line("2026-12-01", "Egreso", "1", "Mi efectivo", "Sueldo");
        line("2026-12-01", "Egreso", "1", "Mi efectivo", "Reparación");
        line("2026-12-01", "Egreso", "1", "Mi efectivo");
        line("2026-12-01", "Egreso", "1", "Mi efectivo", "Hogar", "", "USD");
        line("2026-12-01", "Transferencia", "1", "Mi efectivo");
        line("46363", "Egreso", "1", "Mi efectivo", "Hogar");
        assertThat(rows(upload())).extracting(ImportRow::error).containsExactly("La cuenta «No existe» no existe", "La cuenta «Vieja» está archivada",
                "La categoría «Sueldo» no existe en ese tipo de movimiento",
                "La categoría «Reparación» está repetida; si es una subcategoría, escribe «Categoría > Subcategoría»", "Falta la categoría",
                "La cuenta «Mi efectivo» está en PEN, no en USD", "Falta la cuenta destino",
                "Fecha inválida: usa AAAA-MM-DD o DD/MM/AAAA");
    }

    @Test
    void si_dos_cuentas_se_llaman_igual_decide_la_moneda_o_el_tipo() {
        line("2026-12-01", "Egreso", "1", "Interbank", "Hogar", "", "USD");
        line("2026-12-01", "Egreso", "2", "interbank (tarjeta de credito PEN)", "Hogar");
        line("2026-12-01", "Transferencia", "3", "Interbank (Cuenta de ahorro PEN)", "", "", "PEN", "Interbank (Tarjeta de crédito PEN)");
        line("2026-12-01", "Egreso", "4", "Interbank", "Hogar", "", "PEN");
        line("2026-12-01", "Egreso", "5", "Interbank", "Hogar");
        ImportBatch batch = upload();
        String repeated = "La cuenta «Interbank» está repetida; escribe cuál es, por ejemplo «Interbank (Cuenta de ahorro PEN)»";
        assertThat(rows(batch)).extracting(ImportRow::error).containsExactly(null, null, null, repeated, repeated);
        service.confirm(editor, batch.id()).block();
        assertThat(ledger.movements.values()).extracting(NewTransaction::accountId).containsExactly(DOLLARS.id(), CARD.id(), SAVINGS.id());
        assertThat(ledger.movements.values()).extracting(NewTransaction::toAccountId).containsExactly(null, null, CARD.id());
    }

    @Test
    void confirmar_crea_solo_las_filas_buenas_y_no_se_repite() {
        expense("36", "Pan");
        expense("abc", "x");
        line("2026-12-02", "Egreso", "5", "Mi efectivo", "auto > REPARACION");
        line("2026-12-03", "Transferencia", "7", "Mi efectivo", "", "", "", "Ahorros USD");
        ImportBatch batch = upload();
        ImportBatch confirmed = service.confirm(editor, batch.id()).block();
        assertThat(confirmed.status()).isEqualTo(ImportStatus.CONFIRMED);
        assertThat(List.of(confirmed.totalRows(), confirmed.okRows(), confirmed.errorRows())).containsExactly(4, 3, 1);
        assertThat(ledger.movements.values()).extracting(NewTransaction::categoryId).containsExactly(HOME.id(), CAR_REPAIR.id(), null);
        assertThat(ledger.movements.values()).extracting(NewTransaction::toAccountId).containsExactly(null, null, USD.id());
        assertThat(rows(batch)).filteredOn(ImportRow::isValid).extracting(ImportRow::transactionId)
                .containsExactlyElementsOf(ledger.movements.keySet());
        assertThat(events.published()).singleElement().extracting("entity", "action").containsExactly("import", "CONFIRM");
        assertThat(Expect.thrown(ConflictException.class, () -> service.confirm(editor, batch.id()).block()).code())
                .isEqualTo("IMPORT_INVALID_STATE");
        assertThat(ledger.movements).hasSize(3);
    }

    @Test
    void al_confirmar_se_vuelve_a_comprobar() {
        expense("36", "Pan");
        ImportBatch batch = upload();
        ledger.notes.add("Pan");
        ImportBatch confirmed = service.confirm(editor, batch.id()).block();
        assertThat(List.of(confirmed.okRows(), confirmed.duplicateRows())).containsExactly(0, 1);
        assertThat(ledger.movements).isEmpty();
    }

    @Test
    void deshacer_borra_lo_que_creo_y_descartar_no_toca_nada() {
        expense("36", "Pan");
        ImportBatch batch = upload();
        service.confirm(editor, batch.id()).block();
        service.undo(editor, batch.id()).block();
        assertThat(ledger.movements).isEmpty();
        assertThat(repository.batches.get(batch.id()).status()).isEqualTo(ImportStatus.UNDONE);
        Expect.thrown(ConflictException.class, () -> service.undo(editor, batch.id()).block());

        ImportBatch discarded = upload();
        service.undo(editor, discarded.id()).block();
        assertThat(events.published()).extracting("action").containsExactly("CONFIRM", "UNDO");
    }

    @Test
    void las_fechas_numericas_solo_valen_en_un_excel() {
        excel = true;
        line("46363", "Egreso", "1", "Mi efectivo", "Hogar");
        assertThat(rows(upload()).getFirst().data()).containsEntry("date", "2026-12-07");
    }

    @Test
    void rechaza_archivos_vacios_roles_y_espacios_ajenos() {
        Expect.thrown(ValidationException.class, this::upload);
        Expect.thrown(ValidationException.class, () -> service.upload(editor, Mono.empty()).block());
        Expect.thrown(ForbiddenException.class, () -> service.upload(viewer, Mono.empty()).block());
        expense("36", "Pan");
        UUID id = upload().id();
        Expect.thrown(ForbiddenException.class, () -> service.confirm(viewer, id).block());
        Expect.thrown(ForbiddenException.class, () -> service.undo(viewer, id).block());
        WorkspaceAccess other = new WorkspaceAccess(new WorkspaceId(UUID.randomUUID()), editor.userId(), WorkspaceRole.OWNER);
        Expect.thrown(NotFoundException.class, () -> service.preview(other, id).block());
        Expect.thrown(NotFoundException.class, () -> service.confirm(other, id).block());
        Expect.thrown(NotFoundException.class, () -> service.undo(other, id).block());
    }

    @Test
    void limpia_lo_que_lleva_un_mes_sin_confirmar() {
        assertThat(service.cleanUp().block()).isEqualTo(3L);
        assertThat(repository.cleanedBefore).isEqualTo(clock.instant().minus(Duration.ofDays(30)));
    }

    @Test
    void entiende_en_ingles_el_nombre_completo_de_una_cuenta_y_explica_asi_los_errores() {
        line("2026-12-01", "Expense", "2", "Interbank (credit card PEN)", "Hogar");
        line("2026-12-01", "Transfer", "3", "Interbank (Savings account PEN)", "", "", "PEN", "Interbank (Credit card PEN)");
        line("2026-12-01", "Expense", "4", "Interbank", "Hogar", "", "PEN");
        ImportBatch batch = upload();
        assertThat(ImportPreviewResponse.of(service.preview(editor, batch.id()).block(), Language.ENGLISH).rows()).extracting(ImportPreviewResponse.Row::error)
                .containsExactly(null, null, "More than one account is named “Interbank”. Enter which one, e.g., “Interbank (Savings account PEN)”");
        service.confirm(editor, batch.id()).block();
        assertThat(ledger.movements.values()).extracting(NewTransaction::accountId).containsExactly(CARD.id(), SAVINGS.id());
    }
}
