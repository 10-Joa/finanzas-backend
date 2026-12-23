package com.finanzas.projects.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.CardCriterion;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettings;
import com.finanzas.identity.support.Expect;
import com.finanzas.identity.support.PassThroughTransactionRunner;
import com.finanzas.identity.support.RecordingEventPublisher;
import com.finanzas.identity.support.TestClock;
import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.projects.application.port.in.AreaCommand;
import com.finanzas.projects.application.port.in.ItemCommand;
import com.finanzas.projects.application.port.in.PaymentPlanCommand;
import com.finanzas.projects.application.port.in.ProjectCommand;
import com.finanzas.projects.application.port.in.ProjectPaymentCommand;
import com.finanzas.projects.application.port.in.ProjectSummary;
import com.finanzas.projects.domain.ItemStatus;
import com.finanzas.projects.domain.Project;
import com.finanzas.projects.domain.ProjectArea;
import com.finanzas.projects.domain.ProjectItem;
import com.finanzas.projects.support.FakeProjectLedger;
import com.finanzas.projects.support.InMemoryProjectRepository;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class ProjectServicesTest {

    private static final LocalDate TODAY = LocalDate.parse("2026-12-07");

    private final TestClock clock = new TestClock();   // 2026-12-07 10:00 en Lima
    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final InMemoryProjectRepository repository = new InMemoryProjectRepository();
    private final FakeProjectLedger ledger = new FakeProjectLedger();
    private final PassThroughTransactionRunner tx = new PassThroughTransactionRunner();
    private final RecordingEventPublisher changeEvents = new RecordingEventPublisher();
    private final ChangeLog changes = new ChangeLog(changeEvents, tx, clock);
    private final ProjectsService projects = new ProjectsService(repository, ledger, ledger, tx, clock, changes);
    private final AreasAndItemsService details = new AreasAndItemsService(repository, ledger, tx, clock, changes);
    private final ProjectPaymentsService payments = new ProjectPaymentsService(repository, ledger, id -> Mono.just(new WorkspaceSettings(id,
            Currency.getInstance("PEN"), ZoneId.of("America/Lima"), DayOfWeek.MONDAY, CardCriterion.ON_PAYMENT)), tx, clock);
    private final WorkspaceAccess editor = as(WorkspaceRole.EDITOR);
    private final WorkspaceAccess viewer = as(WorkspaceRole.VIEWER);
    private final UUID bank = UUID.randomUUID();

    private WorkspaceAccess as(WorkspaceRole role) {
        return new WorkspaceAccess(ws, new UserId(UUID.randomUUID()), role);
    }

    private static ProjectCommand named(String name, String status) {
        return new ProjectCommand(name, status, null, null, null, null, null, null);
    }

    private static ItemCommand work(String name, UUID areaId, String budget) {
        return new ItemCommand(name, areaId, new BigDecimal(budget), null, null, null);
    }

    private static ProjectPaymentCommand payment(String amount, UUID account, UUID itemId, String status) {
        return new ProjectPaymentCommand(new BigDecimal(amount), account, null, itemId, null, status);
    }

    private Project project(String name) {
        return projects.create(editor, named(name, null)).block();
    }

    private ItemStatus status(Project project) {
        return projects.summary(viewer, project.id()).block().progress().unassignedItems().get(0).status();
    }

    @Test
    void reintentar_al_dia_siguiente_conserva_la_fecha_del_primer_envio() {
        Project house = project("Casa");
        LocalDate first = payments.pay(editor, house.id(), payment("5", bank, null, null), "clave").block().date();
        clock.advance(Duration.ofDays(1));
        assertThat(payments.pay(editor, house.id(), payment("5", bank, null, null), "clave").block().date()).isEqualTo(first);
        assertThat(payments.pay(editor, house.id(), payment("5", bank, null, null), null).block().date()).isEqualTo(first.plusDays(1));
    }

    @Test
    void pagar_la_mitad_lo_deja_parcial_y_el_resto_pagado() {
        Project house = project("Casa");
        ProjectItem floor = details.createItem(editor, house.id(), work("Enchape", null, "2000")).block();
        assertThat(status(house)).isEqualTo(ItemStatus.PENDING);
        payments.pay(editor, house.id(), payment("1000", bank, floor.id(), null), "clave-1").block();
        assertThat(status(house)).isEqualTo(ItemStatus.PARTIAL);
        payments.pay(editor, house.id(), payment("1000", bank, floor.id(), "POSTED"), null).block();
        assertThat(status(house)).isEqualTo(ItemStatus.PAID);

        RegisteredTransaction first = ledger.movements.get(0);
        assertThat(first.type()).isEqualTo("EXPENSE");
        assertThat(first.date()).isEqualTo(TODAY);
        assertThat(first.categoryId()).isEqualTo(ledger.projectsCategory);
        assertThat(first.projectId()).isEqualTo(house.id());
        assertThat(ledger.keys).containsExactly("clave-1", null);
    }

    @Test
    void el_trabajo_y_el_area_deben_ser_del_proyecto() {
        Project house = project("Casa");
        Project other = project("Boda");
        UUID foreignItem = details.createItem(editor, other.id(), work("Local", null, "10")).block().id();
        UUID foreignArea = details.createArea(editor, other.id(), new AreaCommand("Salón", null)).block().id();
        UUID own = details.createItem(editor, house.id(), work("Piso", null, "10")).block().id();

        assertThat(Expect.thrown(BusinessRuleException.class, () -> payments.pay(editor, house.id(), payment("5", bank, foreignItem, null), null).block()).code()).isEqualTo("ITEM_NOT_IN_PROJECT");
        assertThat(Expect.thrown(BusinessRuleException.class, () -> details.createItem(editor, house.id(), work("Piso", foreignArea, "1")).block()).code()).isEqualTo("ITEM_NOT_IN_PROJECT");
        assertThat(Expect.thrown(BusinessRuleException.class, () -> details.updateItem(editor, house.id(), own, work("Piso", foreignArea, "1")).block()).code()).isEqualTo("ITEM_NOT_IN_PROJECT");
        Expect.thrown(NotFoundException.class, () -> details.updateItem(editor, house.id(), foreignItem, work("Piso", null, "1")).block());
        Expect.thrown(NotFoundException.class, () -> details.deleteItem(editor, house.id(), foreignItem).block());
        Expect.thrown(NotFoundException.class, () -> details.updateArea(editor, house.id(), foreignArea, new AreaCommand("X", 1)).block());
        Expect.thrown(NotFoundException.class, () -> details.deleteArea(editor, house.id(), foreignArea).block());
        assertThat(ledger.movements).isEmpty();
    }

    @Test
    void programa_los_pagos_acordados() {
        Project house = project("Casa");
        List<PaymentPlanCommand.Entry> four = Stream.of(1, 2, 3, 4)
                .map(i -> new PaymentPlanCommand.Entry(new BigDecimal("500"), TODAY.plusMonths(i))).toList();
        List<RegisteredTransaction> planned = payments.schedule(editor, house.id(), new PaymentPlanCommand(bank, null, four)).collectList().block();
        assertThat(planned).hasSize(4).allMatch(m -> m.status().equals("PLANNED") && m.accountId().equals(bank));

        ProjectSummary summary = projects.summary(viewer, house.id()).block();
        assertThat(summary.plannedPayments()).isEqualTo(planned);
        assertThat(summary.progress().paid()).isEqualByComparingTo("0");
        for (List<PaymentPlanCommand.Entry> bad : List.of(List.<PaymentPlanCommand.Entry>of(), Collections.nCopies(61, four.get(0)))) {
            assertThat(Expect.thrown(ValidationException.class, () -> payments.schedule(editor, house.id(),
                    new PaymentPlanCommand(bank, null, bad)).collectList().block()).field()).isEqualTo("payments");
        }
    }

    @Test
    void lo_que_tiene_contenido_no_se_borra() {
        Project house = project("Casa");
        ProjectArea kitchen = details.createArea(editor, house.id(), new AreaCommand("Cocina", null)).block();
        ProjectItem floor = details.createItem(editor, house.id(), work("Piso", kitchen.id(), "10")).block();
        assertThat(Expect.thrown(ConflictException.class, () -> details.deleteArea(editor, house.id(), kitchen.id()).block()).code()).isEqualTo("AREA_NOT_EMPTY");
        payments.pay(editor, house.id(), payment("5", bank, floor.id(), "PLANNED"), null).block();
        assertThat(Expect.thrown(ConflictException.class, () -> details.deleteItem(editor, house.id(), floor.id()).block()).code()).isEqualTo("ITEM_HAS_PAYMENTS");
        assertThat(Expect.thrown(ConflictException.class, () -> projects.delete(editor, house.id()).block()).code()).isEqualTo("PROJECT_HAS_PAYMENTS");

        ledger.movements.clear();
        details.deleteItem(editor, house.id(), floor.id()).block();
        details.deleteArea(editor, house.id(), kitchen.id()).block();
        projects.delete(editor, house.id()).block();
        Expect.thrown(NotFoundException.class, () -> projects.get(viewer, house.id()).block());
    }

    @Test
    void lista_por_estado_y_edita() {
        Project house = project("Casa");
        project("Boda");
        projects.update(editor, house.id(), named("Casa nueva", "in_progress")).block();
        assertThat(projects.list(viewer, "IN_PROGRESS").map(Project::name).collectList().block()).containsExactly("Casa nueva");
        assertThat(projects.list(viewer, null).count().block()).isEqualTo(2);
        Expect.thrown(ValidationException.class, () -> projects.list(viewer, "OTRO").collectList().block());
    }

    @Test
    void exige_editor_para_escribir_y_no_ve_proyectos_de_otro_espacio() {
        UUID id = project("Casa").id();
        PaymentPlanCommand plan = new PaymentPlanCommand(bank, null, List.of(new PaymentPlanCommand.Entry(BigDecimal.ONE, TODAY)));
        for (Mono<?> write : writes(viewer, id, plan)) {
            Expect.thrown(ForbiddenException.class, write::block);
        }
        WorkspaceAccess other = new WorkspaceAccess(new WorkspaceId(UUID.randomUUID()), new UserId(UUID.randomUUID()), WorkspaceRole.OWNER);
        for (Mono<?> write : writes(other, id, plan)) {
            Expect.thrown(NotFoundException.class, write::block);
        }
        Expect.thrown(NotFoundException.class, () -> projects.summary(other, id).block());
        assertThat(projects.list(other, null).collectList().block()).isEmpty();
        assertThat(ledger.movements).isEmpty();
    }

    private List<Mono<?>> writes(WorkspaceAccess access, UUID id, PaymentPlanCommand plan) {
        return List.of(projects.update(access, id, named("X", null)), projects.delete(access, id),
                details.createArea(access, id, new AreaCommand("X", null)), details.createItem(access, id, work("X", null, "1")),
                payments.pay(access, id, payment("1", bank, null, null), null), payments.schedule(access, id, plan).collectList());
    }
}
