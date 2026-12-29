package com.finanzas.savings.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.CardCriterion;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettings;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.identity.support.Expect;
import com.finanzas.identity.support.PassThroughTransactionRunner;
import com.finanzas.identity.support.RecordingEventPublisher;
import com.finanzas.identity.support.TestClock;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.savings.application.port.in.ContributionCommand;
import com.finanzas.savings.application.port.in.GoalCommand;
import com.finanzas.savings.application.port.in.GoalItemCommand;
import com.finanzas.savings.application.port.in.PlaceCommand;
import com.finanzas.savings.application.port.in.SavingsOverview;
import com.finanzas.savings.domain.Contribution;
import com.finanzas.savings.domain.GoalItem;
import com.finanzas.savings.domain.GoalPlace;
import com.finanzas.savings.domain.GoalProfile;
import com.finanzas.savings.domain.SavingsGoal;
import com.finanzas.savings.support.FakeSavingsLedger;
import com.finanzas.savings.support.InMemoryGoals;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.RequestLanguage;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import reactor.core.publisher.Mono;

class SavingsServicesTest {

    private static final LocalDate TODAY = LocalDate.parse("2026-12-07");

    private final TestClock clock = new TestClock();   // 2026-12-07 10:00 en Lima
    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final InMemoryGoals store = new InMemoryGoals();
    private final FakeSavingsLedger ledger = new FakeSavingsLedger();
    private final PassThroughTransactionRunner tx = new PassThroughTransactionRunner();
    private final WorkspaceSettingsProvider settings = id -> Mono.just(new WorkspaceSettings(id, Currency.getInstance("PEN"),
            ZoneId.of("America/Lima"), DayOfWeek.MONDAY, CardCriterion.ON_PAYMENT));
    private final RecordingEventPublisher changeEvents = new RecordingEventPublisher();
    private final ChangeLog changes = new ChangeLog(changeEvents, tx, clock);
    private final GoalsService goals = new GoalsService(store, store, store, ledger, settings, tx, clock, changes);
    private final GoalDetailsService details = new GoalDetailsService(store, tx, clock, changes);
    private final ContributionsService contributions = new ContributionsService(store, store, ledger, settings, tx, clock, changes);
    private final SavingsLedgerHooks hooks = new SavingsLedgerHooks(store, store, ledger, clock);
    private final WorkspaceAccess editor = as(WorkspaceRole.EDITOR);
    private final WorkspaceAccess viewer = as(WorkspaceRole.VIEWER);
    private final UUID bank = ledger.account("PEN", false, false);
    private final UUID savings = ledger.account("PEN", false, false);
    private final UUID usdSavings = ledger.account("USD", false, false);

    private WorkspaceAccess as(WorkspaceRole role) {
        return new WorkspaceAccess(ws, new UserId(UUID.randomUUID()), role);
    }

    private static GoalCommand command(String target, String currency, UUID linked) {
        return new GoalCommand("Viaje", null, target == null ? null : new BigDecimal(target), currency, null, null, null, null, linked, null);
    }

    private SavingsGoal goal(String target, String currency, UUID linked) {
        return goals.create(editor, command(target, currency, linked)).block();
    }

    private static ContributionCommand track(String amount) {
        return new ContributionCommand(new BigDecimal(amount), null, null, null, null, null);
    }

    private static ContributionCommand real(String amount, UUID from, UUID to, String rate) {
        return new ContributionCommand(new BigDecimal(amount), null, null, from, to, rate == null ? null : new BigDecimal(rate));
    }

    private Contribution add(SavingsGoal goal, ContributionCommand command) {
        return contributions.add(editor, goal.id(), command, null).block();
    }

    private BigDecimal saved(SavingsGoal goal) {
        return goals.get(viewer, goal.id()).block().saved();
    }

    private String invalid(SavingsGoal goal, ContributionCommand command) {
        return Expect.thrown(ValidationException.class, () -> add(goal, command)).field();
    }

    @Test
    void un_aporte_de_seguimiento_no_mueve_dinero() {
        SavingsGoal trip = goal("1000", null, null);
        Contribution c = add(trip, track("300"));
        add(trip, track("-100"));
        assertThat(c.date()).isEqualTo(TODAY);
        assertThat(c.transactionId()).isNull();
        assertThat(ledger.movements).isEmpty();
        assertThat(saved(trip)).isEqualByComparingTo("200");
        assertThat(contributions.list(viewer, trip.id()).count().block()).isEqualTo(2);
    }

    @Test
    void un_aporte_real_es_una_transferencia_y_un_retiro_la_inversa() {
        SavingsGoal trip = goal("1000", null, savings);
        Contribution c = add(trip, real("300", bank, savings, null));
        add(trip, real("-50", savings, bank, null));
        assertThat(c.transactionId()).isNotNull();
        assertThat(ledger.movements).extracting(NewTransaction::type).containsExactly("TRANSFER", "TRANSFER");
        NewTransaction in = ledger.movements.get(0);
        NewTransaction out = ledger.movements.get(1);
        assertThat(in.accountId()).isEqualTo(bank);
        assertThat(in.toAccountId()).isEqualTo(savings);
        assertThat(in.amount()).isEqualByComparingTo("300");
        assertThat(in.toAmount()).isNull();
        assertThat(in.note()).isEqualTo("Viaje · aporte");
        assertThat(out.accountId()).isEqualTo(savings);
        assertThat(out.amount()).isEqualByComparingTo("50");
        assertThat(saved(trip)).isEqualByComparingTo("250");
    }

    @Test
    void ahorra_en_dolares_desde_soles() {
        SavingsGoal trip = goal("1000", "usd", usdSavings);
        assertThat(Expect.thrown(BusinessRuleException.class, () -> add(trip, real("100", bank, usdSavings, null))).code()).isEqualTo("EXCHANGE_RATE_REQUIRED");
        add(trip, real("100", bank, usdSavings, "3.75"));
        assertThat(ledger.movements.get(0).amount()).isEqualByComparingTo("375");
        assertThat(ledger.movements.get(0).toAmount()).isEqualByComparingTo("100");
        ledger.rates.put("USDPEN", new BigDecimal("3.70"));
        add(trip, real("-10", usdSavings, bank, null));
        assertThat(ledger.movements.get(1).amount()).isEqualByComparingTo("10");
        assertThat(ledger.movements.get(1).toAmount()).isEqualByComparingTo("37");
        assertThat(saved(trip)).isEqualByComparingTo("90");
        assertThat(invalid(trip, real("1", bank, usdSavings, "0"))).isEqualTo("exchangeRate");
    }

    @Test
    void comprueba_las_cuentas_y_el_sentido() {
        SavingsGoal trip = goal("1000", null, savings);
        add(trip, track("100"));
        assertThat(invalid(trip, real("10", bank, null, null))).isEqualTo("toAccountId");
        assertThat(invalid(trip, real("10", null, savings, null))).isEqualTo("fromAccountId");
        assertThat(invalid(trip, real("10", savings, bank, null))).isEqualTo("fromAccountId");
        assertThat(invalid(trip, real("-10", bank, savings, null))).isEqualTo("toAccountId");
        assertThat(invalid(trip, real("10", bank, usdSavings, "3"))).isEqualTo("toAccountId");
        assertThat(invalid(trip, real("10", bank, ledger.account("PEN", true, false), null))).isEqualTo("toAccountId");
        assertThat(invalid(trip, real("10", ledger.account("PEN", false, true), savings, null))).isEqualTo("fromAccountId");
        assertThat(Expect.thrown(BusinessRuleException.class, () -> add(trip, real("10", bank, bank, null))).code()).isEqualTo("TRANSFER_SAME_ACCOUNT");
        assertThat(ledger.movements).isEmpty();
    }

    @Test
    void un_reintento_con_la_misma_clave_no_duplica() {
        SavingsGoal trip = goal("1000", null, savings);
        ContributionCommand c = real("300", bank, savings, null);
        Contribution first = contributions.add(editor, trip.id(), c, "k1").block();
        assertThat(contributions.add(editor, trip.id(), c, " k1 ").block()).isEqualTo(first);
        assertThat(contributions.add(editor, trip.id(), c, "k2").block()).isNotEqualTo(first);
        assertThat(ledger.movements).hasSize(2);
        for (ContributionCommand other : List.of(real("301", bank, savings, null), track("300"))) {
            assertThat(Expect.thrown(ConflictException.class, () -> contributions.add(editor, trip.id(), other, "k1").block()).code()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        }
        SavingsGoal second = goal("5", null, null);
        assertThat(Expect.thrown(ConflictException.class, () -> contributions.add(editor, second.id(), c, "k1").block()).code()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        hooks.onTransactionDeleted(editor, first.transactionId()).block();
        assertThat(contributions.add(editor, trip.id(), c, "k1").block()).isEqualTo(first);
        assertThat(saved(trip)).isEqualByComparingTo("300");
    }

    /** La otra petición guardó justo antes: el índice único rechaza esta y se devuelve el original. */
    @Test
    void dos_peticiones_iguales_a_la_vez_devuelven_el_mismo_aporte() {
        SavingsGoal trip = goal("1000", null, null);
        InMemoryGoals racing = new InMemoryGoals() {
            @Override
            public Mono<Contribution> save(WorkspaceId workspaceId, Contribution contribution) {
                return super.save(workspaceId, contribution).then(Mono.error(new DuplicateKeyException("pk")));
            }
        };
        racing.save(trip).block();
        ContributionsService service = new ContributionsService(racing, racing, ledger, settings, tx, clock, changes);
        assertThat(service.add(editor, trip.id(), track("300"), "k").block().amount()).isEqualByComparingTo("300");
        assertThat(racing.findByGoal(ws, trip.id()).count().block()).isEqualTo(1);
    }

    private static RegisteredTransaction movement(UUID id, String type, String status, String amount, UUID from, UUID to, String toAmount) {
        return movement(id, type, status, amount, from, to, toAmount, null);
    }

    private static RegisteredTransaction movement(UUID id, String type, String status, String amount, UUID from, UUID to, String toAmount,
                                                  String note) {
        return new RegisteredTransaction(id, type, status, TODAY.minusDays(1), new BigDecimal(amount), "PEN", null, null, from, to,
                toAmount == null ? null : new BigDecimal(toAmount), null, note, null, null, UUID.randomUUID(), Instant.EPOCH, 1);
    }

    @Test
    void el_aporte_sigue_a_su_transferencia() {
        SavingsGoal trip = goal("1000", null, savings);
        UUID id = add(trip, real("300", bank, savings, null)).transactionId();
        hooks.onTransactionUpdated(editor, movement(id, "TRANSFER", "POSTED", "350", bank, savings, null)).block();
        assertThat(saved(trip)).isEqualByComparingTo("350");
        assertThat(contributions.list(viewer, trip.id()).blockFirst().date()).isEqualTo(TODAY.minusDays(1));
        hooks.onTransactionUpdated(editor, movement(id, "TRANSFER", "POSTED", "100", usdSavings, savings, "380")).block();
        assertThat(saved(trip)).isEqualByComparingTo("380");

        assertThat(Expect.thrown(ValidationException.class, () -> hooks.onTransactionUpdated(editor, movement(id, "EXPENSE", "POSTED", "1", bank, null, null)).block()).field()).isEqualTo("type");
        assertThat(Expect.thrown(ValidationException.class, () -> hooks.onTransactionUpdated(editor, movement(id, "TRANSFER", "PLANNED", "1", bank, savings, null)).block()).field()).isEqualTo("status");
        assertThat(Expect.thrown(ValidationException.class, () -> hooks.onTransactionUpdated(editor, movement(id, "TRANSFER", "POSTED", "1", bank, usdSavings, "1")).block()).field()).isEqualTo("toAccountId");
        hooks.onTransactionUpdated(editor, movement(UUID.randomUUID(), "EXPENSE", "POSTED", "1", bank, null, null)).block();
        assertThat(saved(trip)).isEqualByComparingTo("380");

        UUID out = add(trip, real("-80", savings, bank, null)).transactionId();
        hooks.onTransactionUpdated(editor, movement(out, "TRANSFER", "POSTED", "30", savings, usdSavings, "8")).block();
        assertThat(saved(trip)).isEqualByComparingTo("350");
        hooks.onTransactionDeleted(editor, id).block();
        hooks.onTransactionDeleted(editor, out).block();
        assertThat(saved(trip)).isEqualByComparingTo("0");
    }

    @Test
    void la_nota_del_aporte_sigue_a_la_de_su_transferencia() {
        SavingsGoal trip = goal("1000", null, savings);
        UUID id = add(trip, real("300", bank, savings, null)).transactionId();
        hooks.onTransactionUpdated(editor, movement(id, "TRANSFER", "POSTED", "300", bank, savings, null, "Gratificación")).block();
        assertThat(contributions.list(viewer, trip.id()).blockFirst().note()).isEqualTo("Gratificación");
        hooks.onTransactionUpdated(editor, movement(id, "TRANSFER", "POSTED", "300", bank, savings, null, trip.name() + " · aporte")).block();
        assertThat(contributions.list(viewer, trip.id()).blockFirst().note()).isNull();
    }

    @Test
    void la_nota_automatica_va_en_el_idioma_de_quien_aporta() {
        SavingsGoal trip = goal("1000", null, savings);
        UUID id = contributions.add(editor, trip.id(), real("300", bank, savings, null), null)
                .contextWrite(context -> RequestLanguage.write(context, "en-US")).block().transactionId();
        assertThat(ledger.movements.getFirst().note()).isEqualTo("Viaje · contribution");
        // Al editarla desde la app en español sigue sin ser una nota escrita por la persona
        hooks.onTransactionUpdated(editor, movement(id, "TRANSFER", "POSTED", "200", bank, savings, null, "Viaje · contribution")).block();
        assertThat(contributions.list(viewer, trip.id()).blockFirst().note()).isNull();
    }

    @Test
    void la_cuenta_de_ahorro_es_propia_y_de_la_misma_moneda() {
        for (UUID bad : List.of(usdSavings, ledger.account("PEN", true, false), ledger.account("PEN", false, true), UUID.randomUUID())) {
            assertThat(Expect.thrown(ValidationException.class, () -> goal(null, null, bad)).field()).isEqualTo("linkedAccountId");
        }
        assertThat(Expect.thrown(ValidationException.class, () -> goal(null, "XXX", null)).field()).isEqualTo("currency");
        SavingsGoal trip = goal(null, null, savings);
        assertThat(hooks.isAccountInUse(ws, savings).block()).isTrue();
        add(trip, track("5"));
        assertThat(Expect.thrown(ValidationException.class, () -> goals.update(editor, trip.id(), command(null, "USD", null)).block()).field()).isEqualTo("currency");
        assertThat(goals.update(editor, goal(null, null, null).id(), command(null, "USD", usdSavings)).block().currency().getCurrencyCode()).isEqualTo("USD");
    }

    @Test
    void sin_monto_los_rubros_calculan_el_objetivo() {
        SavingsGoal trip = goal(null, null, null);
        GoalItem flights = details.createItem(editor, trip.id(), new GoalItemCommand("Pasajes", new BigDecimal("800"), null)).block();
        details.createItem(editor, trip.id(), new GoalItemCommand("Hotel", new BigDecimal("1000"), null)).block();
        assertThat(goals.get(viewer, trip.id()).block().target()).isEqualByComparingTo("1800");
        details.updateItem(editor, trip.id(), flights.id(), new GoalItemCommand("Pasajes", new BigDecimal("900"), 2)).block();
        assertThat(goals.get(viewer, trip.id()).block().target()).isEqualByComparingTo("1900");
        details.items(viewer, trip.id()).flatMap(i -> details.deleteItem(editor, trip.id(), i.id())).blockLast();
        assertThat(goals.get(viewer, trip.id()).block().target()).isNull();
    }

    @Test
    void agregar_rubros_no_cambia_el_monto_de_la_meta() {
        SavingsGoal trip = goal("3000", null, null);
        details.createItem(editor, trip.id(), new GoalItemCommand("Pasajes", new BigDecimal("800"), null)).block();
        assertThat(goals.get(viewer, trip.id()).block().target()).isEqualByComparingTo("3000");
    }

    @Test
    void lugares_y_ficha() {
        SavingsGoal trip = goal(null, null, null);
        GoalPlace place = details.createPlace(editor, trip.id(), new PlaceCommand("Machu Picchu", null, new BigDecimal("250"), true, 3)).block();
        GoalPlace edited = details.updatePlace(editor, trip.id(), place.id(), new PlaceCommand("Pisac", "nota", null, null, null)).block();
        assertThat(edited.visited()).isTrue();
        assertThat(edited.sortOrder()).isEqualTo(3);
        assertThat(edited.estimatedCost()).isNull();
        SavingsGoal other = goal(null, null, null);
        Expect.thrown(NotFoundException.class, () -> details.updatePlace(editor, other.id(), place.id(), new PlaceCommand("X", null, null, null, null)).block());
        Expect.thrown(NotFoundException.class, () -> details.deletePlace(editor, other.id(), place.id()).block());
        details.deletePlace(editor, trip.id(), place.id()).block();
        assertThat(details.places(viewer, trip.id()).collectList().block()).isEmpty();

        goals.updateProfile(editor, trip.id(), new GoalProfile(" Cusco ", null, "¡Vamos!", null)).block();
        SavingsGoal after = goals.update(editor, trip.id(), command("10", null, null)).block();
        assertThat(after.profile()).isEqualTo(new GoalProfile("Cusco", null, "¡Vamos!", null));
    }

    @Test
    void el_resumen_suma_en_moneda_base_y_avisa_de_lo_que_no_pudo_convertir() {
        add(goal(null, null, null), track("100"));
        add(goal(null, "USD", null), track("10"));
        goal(null, "EUR", null);
        SavingsOverview without = goals.overview(viewer).block();
        assertThat(without.totalSaved()).isEqualByComparingTo("100");
        assertThat(without.withoutRate()).containsExactly(Currency.getInstance("USD"));
        ledger.rates.put("USDPEN", new BigDecimal("3.75"));
        SavingsOverview all = goals.overview(viewer).block();
        assertThat(all.totalSaved()).isEqualByComparingTo("137.50");
        assertThat(all.withoutRate()).isEmpty();
        assertThat(all.goals()).hasSize(3);
    }

    @Test
    void borrar_la_meta_se_lleva_sus_aportes_y_conserva_las_transferencias() {
        SavingsGoal trip = goal(null, null, savings);
        UUID movement = add(trip, real("300", bank, savings, null)).transactionId();
        goals.delete(editor, trip.id()).block();
        Expect.thrown(NotFoundException.class, () -> goals.get(viewer, trip.id()).block());
        assertThat(store.findByTransaction(ws, movement).block()).isNull();
        assertThat(ledger.movements).hasSize(1);
        assertThat(hooks.isAccountInUse(ws, savings).block()).isFalse();
    }

    @Test
    void exige_editor_para_escribir_y_no_ve_metas_de_otro_espacio() {
        UUID id = goal(null, null, null).id();
        for (Mono<?> write : writes(viewer, id)) {
            Expect.thrown(ForbiddenException.class, write::block);
        }
        WorkspaceAccess other = new WorkspaceAccess(new WorkspaceId(UUID.randomUUID()), new UserId(UUID.randomUUID()), WorkspaceRole.OWNER);
        for (Mono<?> write : writes(other, id)) {
            Expect.thrown(NotFoundException.class, write::block);
        }
        Expect.thrown(NotFoundException.class, () -> contributions.list(other, id).collectList().block());
        Expect.thrown(NotFoundException.class, () -> details.items(other, id).collectList().block());
        assertThat(goals.list(other, null).collectList().block()).isEmpty();
    }

    private List<Mono<?>> writes(WorkspaceAccess access, UUID id) {
        return List.of(goals.update(access, id, command(null, null, null)), goals.delete(access, id),
                goals.updateProfile(access, id, GoalProfile.EMPTY), contributions.add(access, id, track("1"), null),
                details.createPlace(access, id, new PlaceCommand("X", null, null, null, null)),
                details.createItem(access, id, new GoalItemCommand("X", BigDecimal.ONE, null)));
    }
}
