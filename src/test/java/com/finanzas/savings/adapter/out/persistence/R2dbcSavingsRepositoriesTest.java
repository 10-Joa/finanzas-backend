package com.finanzas.savings.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.savings.domain.Contribution;
import com.finanzas.savings.domain.CoverAsset;
import com.finanzas.savings.domain.DatePrecision;
import com.finanzas.savings.domain.GoalDraft;
import com.finanzas.savings.domain.GoalItem;
import com.finanzas.savings.domain.GoalPlace;
import com.finanzas.savings.domain.GoalProfile;
import com.finanzas.savings.domain.GoalStatus;
import com.finanzas.savings.domain.SavingsGoal;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.PostgresDatabase;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Currency;
import java.util.List;
import java.util.Random;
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
class R2dbcSavingsRepositoriesTest {

    private static final LocalDate DAY = LocalDate.parse("2026-12-01");
    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final WorkspaceId other = new WorkspaceId(UUID.randomUUID());
    private final UserId user = new UserId(UUID.randomUUID());
    private final UUID bank = UUID.randomUUID();
    private final UUID savings = UUID.randomUUID();
    private DatabaseClient db;
    private R2dbcGoalRepository goals;
    private R2dbcContributionRepository contributions;

    @BeforeEach
    void setUp() {
        db = PostgresDatabase.client();
        goals = new R2dbcGoalRepository(db);
        contributions = new R2dbcContributionRepository(db);
        run("INSERT INTO users (id, name, email, password_hash) VALUES ('" + user.value() + "', 'Ana', '" + user.value() + "@correo.com', 'x')");
        for (WorkspaceId id : List.of(ws, other)) {
            run("INSERT INTO workspaces (id, name, base_currency, timezone) VALUES ('" + id.value() + "', 'Hogar', 'PEN', 'America/Lima')");
        }
        run("INSERT INTO accounts (id, workspace_id, name, type, currency) VALUES ('" + bank + "', '" + ws.value() + "', 'Banco', 'SAVINGS', 'PEN'), ('"
                + savings + "', '" + ws.value() + "', 'Ahorro', 'SAVINGS', 'PEN')");
    }

    private void run(String sql) {
        db.sql(sql).fetch().rowsUpdated().block();
    }

    private SavingsGoal goal(String name, GoalStatus status, Integer priority) {
        return goals.save(SavingsGoal.create(ws, new GoalDraft(name, status, new BigDecimal("3000"), null, LocalDate.parse("2027-07-01"),
                DatePrecision.MONTH, new BigDecimal("250"), new BigDecimal("0.05"), savings, priority), Currency.getInstance("PEN"),
                Instant.parse("2026-12-07T15:00:00Z"))).block();
    }

    private Contribution contribution(SavingsGoal goal, String amount, LocalDate date, UUID transaction) {
        return contributions.save(ws, new Contribution(UUID.randomUUID(), goal.id(), date, new BigDecimal(amount), null, transaction, user)).block();
    }

    private UUID transfer() {
        UUID id = UUID.randomUUID();
        run("INSERT INTO transactions (id, workspace_id, date, type, amount, account_id, to_account_id, created_by) VALUES ('" + id + "', '"
                + ws.value() + "', '2026-12-01', 'TRANSFER', 100, '" + bank + "', '" + savings + "', '" + user.value() + "')");
        return id;
    }

    @Test
    void guarda_edita_lista_por_prioridad_y_borra() {
        SavingsGoal none = goal("Sin prioridad", GoalStatus.ACHIEVED, null);
        SavingsGoal second = goal("Segunda", GoalStatus.ACTIVE, 2);
        SavingsGoal first = goal("Primera", GoalStatus.ACTIVE, 1);
        assertThat(goals.findById(ws, none.id()).block()).isEqualTo(none);
        assertThat(goals.findAll(ws, null).collectList().block()).containsExactly(first, second, none);
        assertThat(goals.findAll(ws, GoalStatus.ACHIEVED).collectList().block()).containsExactly(none);
        assertThat(goals.findAll(other, null).collectList().block()).isEmpty();
        assertThat(goals.findById(other, none.id()).block()).isNull();

        SavingsGoal bare = first.revise(new GoalDraft("Solo nombre", null, null, null, null, null, null, null, null, null), Instant.now())
                .withProfile(new GoalProfile("Cusco", "6 días", "¡Vamos!", "nota"));
        goals.update(bare).block();
        assertThat(goals.findByIdForUpdate(ws, first.id()).block()).isEqualTo(bare);
        goals.markDeleted(other, first.id(), Instant.now()).block();
        assertThat(goals.findById(ws, first.id()).block()).isNotNull();
        goals.markDeleted(ws, first.id(), Instant.now()).block();
        assertThat(goals.findById(ws, first.id()).block()).isNull();
        assertThat(goals.findByIdForUpdate(ws, first.id()).block()).isNull();
    }

    @Test
    void suma_rubros_y_aportes_vigentes() {
        SavingsGoal trip = goal("Viaje", null, null);
        GoalItem flights = goals.saveItem(ws, GoalItem.create(trip, "Pasajes", new BigDecimal("800"), 2)).block();
        GoalItem hotel = goals.saveItem(ws, GoalItem.create(trip, "Hotel", new BigDecimal("1000"), 1)).block();
        assertThat(goals.findItems(ws, trip.id()).collectList().block()).containsExactly(hotel, flights);
        contribution(trip, "500", DAY, null);
        contribution(trip, "-120.50", DAY, null);
        UUID movement = transfer();
        contribution(trip, "100", DAY, movement);
        SavingsGoal read = goals.findById(ws, trip.id()).block();
        assertThat(read.itemsTotal()).isEqualByComparingTo("1800");
        assertThat(read.saved()).isEqualByComparingTo("479.50");

        goals.updateItem(ws, flights.revise(trip, "Vuelos", new BigDecimal("900"), null)).block();
        goals.markItemDeleted(ws, hotel.id(), Instant.now()).block();
        contributions.markDeletedByTransaction(other, movement, Instant.now()).block();
        assertThat(goals.findById(ws, trip.id()).block().saved()).isEqualByComparingTo("479.50");
        contributions.markDeletedByTransaction(ws, movement, Instant.now()).block();
        read = goals.findById(ws, trip.id()).block();
        assertThat(read.itemsTotal()).isEqualByComparingTo("900");
        assertThat(read.saved()).isEqualByComparingTo("379.50");
        contributions.markDeletedByGoal(ws, trip.id(), Instant.now()).block();
        assertThat(goals.findById(ws, trip.id()).block().saved()).isEqualByComparingTo("0");
    }

    @Test
    void suma_desde_una_fecha_y_borra_un_aporte() {
        SavingsGoal trip = goal("Viaje", null, null);
        Contribution first = contribution(trip, "100", DAY, null);
        contribution(trip, "40", DAY.minusDays(1), null);
        contribution(trip, "-10", DAY.plusDays(1), null);
        contribution(goal("Otra", null, null), "999", DAY, null);
        assertThat(contributions.sumSince(ws, trip.id(), DAY).block()).isEqualByComparingTo("90");
        assertThat(contributions.sumSince(other, trip.id(), DAY).block()).isEqualByComparingTo("0");
        contributions.markContributionDeleted(other, first.id(), Instant.now()).block();
        assertThat(contributions.sumSince(ws, trip.id(), DAY).block()).isEqualByComparingTo("90");
        contributions.markContributionDeleted(ws, first.id(), Instant.now()).block();
        assertThat(contributions.sumSince(ws, trip.id(), DAY).block()).isEqualByComparingTo("-10");
        assertThat(goals.findById(ws, trip.id()).block().saved()).isEqualByComparingTo("30");
    }

    private long rows(String table) {
        return db.sql("SELECT count(*) AS n FROM " + table + " WHERE workspace_id = '" + ws.value() + "'")
                .map(row -> row.get("n", Long.class)).one().block();
    }

    @Test
    void guarda_y_reemplaza_la_foto() {
        R2dbcCoverAssetRepository covers = new R2dbcCoverAssetRepository(db);
        SavingsGoal trip = goal("Viaje", null, null);
        assertThat(covers.findCover(ws, trip.id()).block()).isNull();
        byte[] big = new byte[CoverAsset.MAX_BYTES];
        new Random(1).nextBytes(big);
        CoverAsset first = new CoverAsset(UUID.randomUUID(), "image/png", big);
        covers.replace(trip, first).block();
        CoverAsset read = covers.findCover(ws, trip.id()).block();
        assertThat(read.id()).isEqualTo(first.id());
        assertThat(read.mime()).isEqualTo("image/png");
        assertThat(Arrays.equals(read.content(), big)).isTrue();

        SavingsGoal withPhoto = goals.findById(ws, trip.id()).block();
        assertThat(withPhoto.coverAssetId()).isEqualTo(first.id());
        CoverAsset second = new CoverAsset(UUID.randomUUID(), "image/jpeg", new byte[] {0, -1, 7});
        covers.replace(withPhoto, second).block();
        assertThat(covers.findCover(ws, trip.id()).block().content()).containsExactly(0, -1, 7);
        assertThat(covers.findCover(other, trip.id()).block()).isNull();
        assertThat(rows("assets")).isEqualTo(1);
        assertThat(rows("asset_contents")).isEqualTo(1);
        goals.update(goals.findById(ws, trip.id()).block()).block();
        assertThat(covers.findCover(ws, trip.id()).block().id()).isEqualTo(second.id());

        covers.remove(goals.findById(ws, trip.id()).block()).block();
        assertThat(goals.findById(ws, trip.id()).block().coverAssetId()).isNull();
        assertThat(rows("assets")).isZero();
        assertThat(rows("asset_contents")).isZero();
    }

    @Test
    void lugares_en_su_orden() {
        SavingsGoal trip = goal("Viaje", null, null);
        GoalPlace b = goals.savePlace(ws, GoalPlace.create(trip, "Pisac", null, null, null, 2)).block();
        GoalPlace a = goals.savePlace(ws, GoalPlace.create(trip, "Machu Picchu", "nota", new BigDecimal("250.00"), true, 1)).block();
        assertThat(goals.findPlaces(ws, trip.id()).collectList().block()).containsExactly(a, b);
        assertThat(goals.findPlaces(other, trip.id()).collectList().block()).isEmpty();
        GoalPlace edited = b.revise(trip, "Pisac", "x", new BigDecimal("10.00"), true, 0);
        goals.updatePlace(ws, edited).block();
        goals.markPlaceDeleted(ws, a.id(), Instant.now()).block();
        assertThat(goals.findPlaces(ws, trip.id()).collectList().block()).containsExactly(edited);
    }

    @Test
    void aportes_del_mas_reciente_al_mas_antiguo() {
        SavingsGoal trip = goal("Viaje", null, null);
        UUID movement = transfer();
        Contribution old = contribution(trip, "100.00", DAY, movement);
        Contribution recent = contribution(trip, "50.00", DAY.plusDays(3), null);
        assertThat(contributions.findByGoal(ws, trip.id()).collectList().block()).containsExactly(recent, old);
        assertThat(contributions.findByTransaction(ws, movement).block()).isEqualTo(old);
        assertThat(contributions.findByTransaction(other, movement).block()).isNull();
        contributions.update(ws, old.corrected(DAY.plusDays(1), new BigDecimal("120.00"), "Otra nota")).block();
        assertThat(contributions.findByTransaction(ws, movement).block()).isEqualTo(old.corrected(DAY.plusDays(1), new BigDecimal("120.00"), "Otra nota"));
        contributions.update(ws, old.corrected(DAY, new BigDecimal("120.00"), null)).block();
        assertThat(contributions.findByTransaction(ws, movement).block().note()).isNull();
        contributions.markDeletedByTransaction(ws, movement, Instant.now()).block();
        assertThat(contributions.findByTransaction(ws, movement).block()).isNull();
        assertThat(contributions.findAnyById(ws, old.id()).block()).isNotNull();
        assertThat(contributions.findAnyById(other, old.id()).block()).isNull();
    }

    @Test
    void solo_las_metas_abiertas_ocupan_la_cuenta() {
        goal("Lograda", GoalStatus.ACHIEVED, null);
        assertThat(goals.existsOpenWithAccount(ws, savings).block()).isFalse();
        SavingsGoal idea = goal("Idea", null, null);
        assertThat(goals.existsOpenWithAccount(ws, savings).block()).isTrue();
        assertThat(goals.existsOpenWithAccount(other, savings).block()).isFalse();
        goals.markDeleted(ws, idea.id(), Instant.now()).block();
        assertThat(goals.existsOpenWithAccount(ws, savings).block()).isFalse();
    }

    /** Dos retiros a la vez: el segundo espera y lee la suma que dejó el primero. */
    @Test
    void el_bloqueo_lee_las_sumas_al_dia() {
        SavingsGoal trip = goal("Viaje", null, null);
        contribution(trip, "100", DAY, null);
        TransactionalOperator tx = TransactionalOperator.create(new R2dbcTransactionManager(db.getConnectionFactory()));
        Mono<BigDecimal> withdraw = tx.transactional(goals.findByIdForUpdate(ws, trip.id()).delayElement(Duration.ofMillis(200))
                .flatMap(g -> contributions.save(ws, new Contribution(UUID.randomUUID(), g.id(), DAY, new BigDecimal("-60"), null, null, user))
                        .thenReturn(g.saved())));
        List<BigDecimal> seen = Flux.merge(withdraw, withdraw).collectList().block();
        assertThat(seen).usingElementComparator(BigDecimal::compareTo).containsExactly(new BigDecimal("100"), new BigDecimal("40"));
    }
}
