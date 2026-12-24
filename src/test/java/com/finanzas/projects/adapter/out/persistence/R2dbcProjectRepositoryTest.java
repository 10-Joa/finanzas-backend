package com.finanzas.projects.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.projects.application.port.out.ProjectPaymentsQueryPort;
import com.finanzas.projects.domain.ItemDraft;
import com.finanzas.projects.domain.Project;
import com.finanzas.projects.domain.ProjectArea;
import com.finanzas.projects.domain.ProjectDraft;
import com.finanzas.projects.domain.ProjectItem;
import com.finanzas.projects.domain.ProjectStatus;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.PostgresDatabase;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.connection.R2dbcTransactionManager;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.transaction.reactive.TransactionalOperator;
import org.testcontainers.junit.jupiter.Testcontainers;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Testcontainers(disabledWithoutDocker = true)
class R2dbcProjectRepositoryTest {

    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final WorkspaceId other = new WorkspaceId(UUID.randomUUID());
    private final UUID user = UUID.randomUUID();
    private final UUID bank = UUID.randomUUID();
    private final UUID category = UUID.randomUUID();
    private DatabaseClient db;
    private TransactionalOperator tx;
    private R2dbcProjectRepository repository;
    private R2dbcProjectPaymentsQuery payments;
    private R2dbcProjectLinkValidator links;
    private Project house;

    @BeforeEach
    void setUp() {
        db = PostgresDatabase.client();
        tx = TransactionalOperator.create(new R2dbcTransactionManager(db.getConnectionFactory()));
        repository = new R2dbcProjectRepository(db);
        payments = new R2dbcProjectPaymentsQuery(db);
        links = new R2dbcProjectLinkValidator(db);
        run("INSERT INTO users (id, name, email, password_hash) VALUES ('" + user + "', 'Ana', '" + user + "@correo.com', 'x')");
        for (WorkspaceId id : List.of(ws, other)) {
            run("INSERT INTO workspaces (id, name, base_currency, timezone) VALUES ('" + id.value() + "', 'Hogar', 'PEN', 'America/Lima')");
        }
        run("INSERT INTO accounts (id, workspace_id, name, type, currency) VALUES ('" + bank + "', '" + ws.value() + "', 'Banco', 'SAVINGS', 'PEN')");
        run("INSERT INTO categories (id, workspace_id, name, kind) VALUES ('" + category + "', '" + ws.value() + "', 'Proyectos', 'EXPENSE')");
        house = project("Casa", null);
    }

    private void run(String sql) {
        db.sql(sql).fetch().rowsUpdated().block();
    }

    private Project project(String name, ProjectStatus status) {
        return repository.save(Project.create(ws, new ProjectDraft(name, status, new BigDecimal("15000"), "Lima", "Andes",
                LocalDate.parse("2026-11-16"), LocalDate.parse("2026-12-27"), "nota"))).block();
    }

    private ProjectItem item(UUID projectId, UUID areaId, Integer order) {
        return repository.saveItem(ws, ProjectItem.create(projectId, new ItemDraft("Piso", areaId, new BigDecimal("2000"),
                LocalDate.parse("2026-11-16"), LocalDate.parse("2026-11-20"), order))).block();
    }

    private Mono<Long> expense(String status, String amount, String base, UUID projectId, UUID itemId) {
        return db.sql("INSERT INTO transactions (workspace_id, date, type, status, amount, exchange_rate, amount_base, account_id, "
                + "category_id, project_id, project_item_id, created_by) VALUES ('" + ws.value() + "', '2026-12-01', 'EXPENSE', '" + status
                + "', " + amount + ", " + (base == null ? "NULL, NULL" : "3.75, " + base) + ", '" + bank + "', '" + category + "', '"
                + projectId + "', " + (itemId == null ? "NULL" : "'" + itemId + "'") + ", '" + user + "')").fetch().rowsUpdated();
    }

    @Test
    void guarda_edita_lista_y_borra_un_proyecto() {
        assertThat(repository.findById(ws, house.id()).block()).isEqualTo(house);
        Project bare = house.revise(new ProjectDraft("Depa", ProjectStatus.DONE, null, null, null, null, null, null));
        repository.update(bare).block();
        assertThat(repository.findByIdForUpdate(ws, house.id()).block()).isEqualTo(bare);
        Project wedding = project("Boda", ProjectStatus.PLANNED);
        assertThat(repository.findAll(ws, null).collectList().block()).containsExactly(bare, wedding);
        assertThat(repository.findAll(ws, ProjectStatus.PLANNED).collectList().block()).containsExactly(wedding);
        assertThat(repository.findAll(other, null).collectList().block()).isEmpty();
        assertThat(repository.findById(other, house.id()).block()).isNull();
        repository.markDeleted(other, house.id(), Instant.now()).block();
        assertThat(repository.findById(ws, house.id()).block()).isNotNull();
        repository.markDeleted(ws, house.id(), Instant.now()).block();
        assertThat(repository.findById(ws, house.id()).block()).isNull();
        assertThat(repository.findAll(ws, null).collectList().block()).containsExactly(wedding);
    }

    @Test
    void areas_y_trabajos_en_su_orden() {
        ProjectArea living = repository.saveArea(ws, ProjectArea.create(house.id(), "Sala", 2)).block();
        ProjectArea kitchen = repository.saveArea(ws, ProjectArea.create(house.id(), "Cocina", 1)).block();
        assertThat(repository.findAreas(ws, house.id()).collectList().block()).containsExactly(kitchen, living);
        ProjectArea renamed = living.revise("Comedor", 0);
        repository.updateArea(ws, renamed).block();
        assertThat(repository.findAreas(ws, house.id()).collectList().block()).containsExactly(renamed, kitchen);

        ProjectItem second = item(house.id(), kitchen.id(), 2);
        ProjectItem first = item(house.id(), null, 1);
        assertThat(repository.findItems(ws, house.id()).collectList().block()).containsExactly(first, second);
        assertThat(repository.findItems(other, house.id()).collectList().block()).isEmpty();
        ProjectItem moved = second.revise(new ItemDraft("Techo", null, null, null, null, 0));
        repository.updateItem(ws, moved).block();
        repository.markItemDeleted(ws, first.id(), Instant.now()).block();
        assertThat(repository.findItems(ws, house.id()).collectList().block()).containsExactly(moved);
        repository.markAreaDeleted(ws, kitchen.id(), Instant.now()).block();
        assertThat(repository.findAreas(ws, house.id()).collectList().block()).containsExactly(renamed);
    }

    @Test
    void suma_los_egresos_confirmados_en_moneda_base() {
        ProjectItem floor = item(house.id(), null, null);
        assertThat(payments.projectHasMovements(ws, house.id()).block()).isFalse();
        expense("POSTED", "1000", null, house.id(), floor.id()).block();
        expense("POSTED", "100", "375", house.id(), floor.id()).block();
        expense("POSTED", "50", null, house.id(), null).block();
        expense("PLANNED", "700", null, house.id(), null).block();
        run("INSERT INTO categories (id, workspace_id, name, kind) VALUES ('" + UUID.randomUUID() + "', '" + ws.value() + "', 'Otros', 'INCOME')");
        run("INSERT INTO transactions (workspace_id, date, type, amount, account_id, category_id, project_id, created_by) SELECT workspace_id, '2026-12-01', "
                + "'INCOME', 9, '" + bank + "', id, '" + house.id() + "', '" + user + "' FROM categories WHERE kind = 'INCOME' AND workspace_id = '" + ws.value() + "'");

        ProjectPaymentsQueryPort.Totals totals = payments.totals(ws, house.id()).block();
        assertThat(totals.byItem()).containsOnlyKeys(floor.id());
        assertThat(totals.byItem().get(floor.id())).isEqualByComparingTo("1375");
        assertThat(totals.withoutItem()).isEqualByComparingTo("50");
        assertThat(payments.totals(other, house.id()).block().byItem()).isEmpty();
        assertThat(payments.itemHasMovements(ws, floor.id()).block()).isTrue();
        assertThat(payments.projectHasMovements(other, house.id()).block()).isFalse();
        run("UPDATE transactions SET deleted_at = now() WHERE workspace_id = '" + ws.value() + "'");
        assertThat(payments.projectHasMovements(ws, house.id()).block()).isFalse();
        assertThat(payments.totals(ws, house.id()).block().withoutItem()).isEqualByComparingTo("0");
    }

    @Test
    void solo_se_vincula_a_algo_vigente_y_del_mismo_proyecto() {
        Project wedding = project("Boda", null);
        ProjectItem floor = item(house.id(), null, null);
        links.check(ws, house.id(), floor.id()).block();
        links.check(ws, house.id(), null).block();
        assertThat(Expect.thrown(BusinessRuleException.class, () -> links.check(ws, wedding.id(), floor.id()).block()).code()).isEqualTo("ITEM_NOT_IN_PROJECT");
        assertThat(Expect.thrown(ValidationException.class, () -> links.check(other, house.id(), null).block()).field()).isEqualTo("projectId");
        repository.markItemDeleted(ws, floor.id(), Instant.now()).block();
        assertThat(Expect.thrown(ValidationException.class, () -> links.check(ws, house.id(), floor.id()).block()).field()).isEqualTo("projectItemId");
        repository.markDeleted(ws, house.id(), Instant.now()).block();
        assertThat(Expect.thrown(ValidationException.class, () -> links.check(ws, house.id(), null).block()).field()).isEqualTo("projectId");
    }

    /** Alguien borra el proyecto mientras otra persona registra un pago: el pago espera y ya no lo encuentra. */
    @Test
    void un_pago_simultaneo_no_queda_en_un_proyecto_borrado() {
        Mono<String> delete = tx.transactional(repository.findByIdForUpdate(ws, house.id())
                .flatMap(p -> payments.projectHasMovements(ws, p.id()))
                .delayElement(Duration.ofMillis(500))
                .flatMap(used -> repository.markDeleted(ws, house.id(), Instant.now()).thenReturn("borrado")));
        Mono<String> pay = tx.transactional(links.check(ws, house.id(), null).then(expense("POSTED", "10", null, house.id(), null))
                .thenReturn("pagado")).onErrorResume(ValidationException.class, e -> Mono.just(e.field()));
        assertThat(Flux.merge(delete, pay.delaySubscription(Duration.ofMillis(150))).collectList().block())
                .containsExactlyInAnyOrder("borrado", "projectId");
        assertThat(payments.projectHasMovements(ws, house.id()).block()).isFalse();
    }
}
