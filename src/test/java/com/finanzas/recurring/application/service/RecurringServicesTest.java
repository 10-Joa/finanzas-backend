package com.finanzas.recurring.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.CardCriterion;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceOwnerAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettings;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.identity.support.Expect;
import com.finanzas.identity.support.PassThroughTransactionRunner;
import com.finanzas.identity.support.RecordingEventPublisher;
import com.finanzas.identity.support.TestClock;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.ScheduledData;
import com.finanzas.recurring.application.port.in.RecurringRuleCommand;
import com.finanzas.recurring.application.port.in.RegisterOccurrenceCommand;
import com.finanzas.recurring.domain.RecurringRule;
import com.finanzas.recurring.support.FakeLedger;
import com.finanzas.recurring.support.InMemoryRecurringRuleRepository;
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
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class RecurringServicesTest {

    private final TestClock clock = new TestClock();   // 2026-12-07 10:00 en Lima
    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final UserId ownerId = new UserId(UUID.randomUUID());
    private final Map<WorkspaceId, String> zones = new HashMap<>(Map.of(ws, "America/Lima"));
    private final UUID account = UUID.randomUUID();
    private final UUID category = UUID.randomUUID();
    private final InMemoryRecurringRuleRepository rules = new InMemoryRecurringRuleRepository();
    private final FakeLedger ledger = new FakeLedger();
    private final WorkspaceSettingsProvider settings = id -> Mono.justOrEmpty(zones.get(id)).map(zone -> new WorkspaceSettings(id,
            Currency.getInstance("PEN"), ZoneId.of(zone), DayOfWeek.MONDAY, CardCriterion.ON_PAYMENT));
    private final WorkspaceOwnerAccess owners = id -> Mono.just(new WorkspaceAccess(id, ownerId, WorkspaceRole.OWNER));
    private final RecordingEventPublisher changeEvents = new RecordingEventPublisher();
    private final ChangeLog changes = new ChangeLog(changeEvents, new PassThroughTransactionRunner(), clock);
    private final RecurringRulesService service = new RecurringRulesService(rules, ledger, settings, clock, changes, new PassThroughTransactionRunner());
    private final GenerateDueTransactionsService job = new GenerateDueTransactionsService(rules, ledger, settings, owners, clock);
    private final RegisterOccurrenceService early = new RegisterOccurrenceService(rules, ledger, settings, clock, changes,
            new PassThroughTransactionRunner());
    private final RecurringUsage usage = new RecurringUsage(rules);

    private WorkspaceAccess as(WorkspaceRole role) {
        return new WorkspaceAccess(ws, new UserId(UUID.randomUUID()), role);
    }

    private RecurringRuleCommand command(String amount, int day, String start, Boolean estimated, Boolean active) {
        return new RecurringRuleCommand("Gimnasio", "EXPENSE", new BigDecimal(amount), account, category, day, null,
                LocalDate.parse(start), null, estimated, active);
    }

    private RecurringRule create(int day, String start) {
        return service.create(as(WorkspaceRole.EDITOR), command("50", day, start, null, null)).block();
    }

    private int run() {
        return job.generateDue().block();
    }

    @Test
    void genera_el_movimiento_del_mes_a_nombre_del_dueno_y_solo_una_vez() {
        RecurringRule rule = create(5, "2026-12-01");

        assertThat(run()).isEqualTo(1);
        assertThat(run()).isZero();

        assertThat(ledger.movements()).hasSize(1);
        NewTransaction movement = ledger.movements().get(0);
        assertThat(movement.date()).isEqualTo("2026-12-05");
        assertThat(movement.type()).isEqualTo("EXPENSE");
        assertThat(movement.status()).isEqualTo("POSTED");
        assertThat(movement.note()).isEqualTo("Gimnasio");
        assertThat(movement.amount()).isEqualByComparingTo("50");
        assertThat(ledger.authors.get(0).userId()).isEqualTo(ownerId);
        assertThat(ledger.authors.get(0).workspaceId()).isEqualTo(ws);
        assertThat(rules.get(rule.id()).nextRun()).isEqualTo("2027-01-05");
    }

    @Test
    void una_regla_estimada_genera_un_pendiente() {
        service.create(as(WorkspaceRole.EDITOR), command("92", 5, "2026-12-01", true, null)).block();
        run();
        assertThat(ledger.movements().get(0).status()).isEqualTo("PLANNED");
    }

    @Test
    void se_pone_al_dia_con_los_meses_que_el_servidor_estuvo_apagado() {
        create(31, "2026-12-01");
        clock.advance(Duration.ofDays(90));   // 2027-03-07

        assertThat(run()).isEqualTo(3);
        assertThat(ledger.movements()).extracting(NewTransaction::date)
                .containsExactly(LocalDate.parse("2026-12-31"), LocalDate.parse("2027-01-31"), LocalDate.parse("2027-02-28"));
    }

    @Test
    void hoy_es_el_del_calendario_de_cada_espacio() {
        create(8, "2026-12-01");   // en Lima todavía es 7
        run();
        assertThat(ledger.movements()).isEmpty();

        zones.put(ws, "Pacific/Kiritimati");   // UTC+14: ya es 8
        run();
        assertThat(ledger.movements()).hasSize(1);
    }

    @Test
    void si_se_corta_tras_registrar_el_movimiento_el_reintento_no_lo_duplica() {
        create(5, "2026-12-01");
        rules.failNextAdvance = true;

        assertThat(run()).isZero();
        assertThat(run()).isEqualTo(1);
        assertThat(ledger.movements()).hasSize(1);
    }

    @Test
    void otra_instancia_que_leyo_antes_no_duplica_ni_mueve_la_fecha_dos_veces() {
        RecurringRule rule = create(5, "2026-12-01");
        rules.freezeNextFindDue();
        rules.advance(rule, LocalDate.parse("2027-01-05")).block();

        assertThat(run()).isZero();
        assertThat(rules.get(rule.id()).nextRun()).isEqualTo("2027-01-05");
    }

    @Test
    void cambiar_el_dia_despues_de_generar_no_repite_el_mes() {
        RecurringRule rule = create(5, "2026-12-01");
        run();
        service.update(as(WorkspaceRole.EDITOR), rule.id(), command("70", 6, "2026-12-01", null, null)).block();

        run();

        assertThat(ledger.movements()).hasSize(1);
        assertThat(rules.get(rule.id()).nextRun()).isEqualTo("2027-01-06");
    }

    @Test
    void si_se_corta_y_la_regla_se_edita_antes_del_reintento_el_mes_no_se_repite() {
        RecurringRule rule = create(5, "2026-12-01");
        rules.failNextAdvance = true;
        run();
        service.update(as(WorkspaceRole.EDITOR), rule.id(), command("70", 5, "2026-12-01", null, null)).block();

        run();

        assertThat(ledger.movements()).extracting(NewTransaction::amount).containsExactly(new BigDecimal("50"));
        assertThat(rules.get(rule.id()).nextRun()).isEqualTo("2027-01-05");
    }

    @Test
    void una_regla_que_falla_no_detiene_a_las_demas_y_se_reintenta() {
        RecurringRule failing = create(4, "2026-12-01");
        ledger.failingAccounts.add(account);
        UUID other = UUID.randomUUID();
        service.create(as(WorkspaceRole.EDITOR), new RecurringRuleCommand("Sueldo", "INCOME", BigDecimal.TEN, other, category, 5, null,
                LocalDate.parse("2026-12-01"), null, null, null)).block();

        assertThat(run()).isEqualTo(1);
        assertThat(rules.get(failing.id()).nextRun()).isEqualTo("2026-12-04");

        ledger.failingAccounts.clear();
        assertThat(run()).isEqualTo(1);
        assertThat(ledger.movements()).hasSize(2);
    }

    private RegisterOccurrenceCommand occurrence(String dueDate, String date, String amount) {
        return new RegisterOccurrenceCommand(dueDate == null ? null : LocalDate.parse(dueDate), date == null ? null : LocalDate.parse(date),
                amount == null ? null : new BigDecimal(amount), null, null);
    }

    private String conflict(RecurringRule rule, String dueDate) {
        return Expect.thrown(ConflictException.class,
                () -> early.register(as(WorkspaceRole.EDITOR), rule.id(), occurrence(dueDate, null, null)).block()).code();
    }

    @Test
    void se_registra_antes_de_su_dia_con_la_fecha_y_el_monto_reales_y_ese_mes_ya_no_se_genera() {
        RecurringRule rule = service.create(as(WorkspaceRole.EDITOR), command("4000", 28, "2026-12-01", true, null)).block();

        RecurringRule next = early.register(as(WorkspaceRole.EDITOR), rule.id(), occurrence("2026-12-28", "2026-12-06", "4100")).block();

        assertThat(next.nextRun()).isEqualTo("2027-01-28");
        NewTransaction movement = ledger.movements().get(0);
        assertThat(movement.date()).isEqualTo("2026-12-06");
        assertThat(movement.amount()).isEqualByComparingTo("4100");
        assertThat(movement.status()).isEqualTo("POSTED");
        assertThat(movement.note()).isEqualTo("Gimnasio");
        assertThat(movement.accountId()).isEqualTo(account);

        clock.advance(Duration.ofDays(25));   // 2027-01-01
        assertThat(run()).isZero();
        assertThat(ledger.movements()).hasSize(1);
        clock.advance(Duration.ofDays(28));   // 2027-01-29
        assertThat(run()).isEqualTo(1);
        assertThat(ledger.movements().get(1).date()).isEqualTo("2027-01-28");
    }

    @Test
    void sin_datos_se_registra_con_los_de_la_regla_y_fecha_de_hoy() {
        RecurringRule rule = create(28, "2026-12-01");
        early.register(as(WorkspaceRole.EDITOR), rule.id(), occurrence("2026-12-28", null, null)).block();
        assertThat(ledger.movements().get(0).date()).isEqualTo("2026-12-07");
        assertThat(ledger.movements().get(0).amount()).isEqualByComparingTo("50");
    }

    @Test
    void repetirlo_no_registra_el_mes_siguiente() {
        RecurringRule rule = create(28, "2026-12-01");
        early.register(as(WorkspaceRole.EDITOR), rule.id(), occurrence("2026-12-28", null, null)).block();
        assertThat(conflict(rule, "2026-12-28")).isEqualTo("OCCURRENCE_NOT_PENDING");
        assertThat(ledger.movements()).hasSize(1);
        assertThat(rules.get(rule.id()).nextRun()).isEqualTo("2027-01-28");
    }

    @Test
    void si_el_job_ya_genero_ese_mes_no_se_duplica() {
        RecurringRule rule = create(5, "2026-12-01");
        rules.failNextAdvance = true;
        run();
        assertThat(conflict(rule, "2026-12-05")).isEqualTo("OCCURRENCE_NOT_PENDING");
        assertThat(ledger.movements()).hasSize(1);
    }

    @Test
    void registrar_antes_y_luego_editar_la_regla_no_repite_el_mes() {
        RecurringRule rule = create(28, "2026-12-01");
        early.register(as(WorkspaceRole.EDITOR), rule.id(), occurrence("2026-12-28", null, null)).block();
        assertThat(service.update(as(WorkspaceRole.EDITOR), rule.id(), command("70", 30, "2026-12-01", null, null)).block().nextRun())
                .isEqualTo("2027-01-30");
    }

    @Test
    void no_se_registra_en_pausa_sin_permiso_sin_fecha_ni_desde_otro_espacio() {
        RecurringRule paused = service.create(as(WorkspaceRole.EDITOR), command("50", 28, "2026-12-01", null, false)).block();
        assertThat(conflict(paused, "2026-12-28")).isEqualTo("OCCURRENCE_NOT_PENDING");

        RecurringRule rule = create(28, "2026-12-01");
        RegisterOccurrenceCommand c = occurrence("2026-12-28", null, null);
        Expect.thrown(ForbiddenException.class, () -> early.register(as(WorkspaceRole.VIEWER), rule.id(), c).block());
        assertThat(Expect.thrown(ValidationException.class, () -> early.register(as(WorkspaceRole.EDITOR), rule.id(),
                occurrence(null, null, null)).block()).field()).isEqualTo("dueDate");
        WorkspaceId ws2 = new WorkspaceId(UUID.randomUUID());
        zones.put(ws2, "America/Lima");
        Expect.thrown(NotFoundException.class,
                () -> early.register(new WorkspaceAccess(ws2, ownerId, WorkspaceRole.OWNER), rule.id(), c).block());
        assertThat(ledger.movements()).isEmpty();
    }

    @Test
    void un_espacio_borrado_se_salta() {
        create(5, "2026-12-01");
        zones.clear();
        assertThat(run()).isZero();
        assertThat(ledger.movements()).isEmpty();
    }

    @Test
    void una_regla_en_pausa_no_genera_y_al_editarla_se_conserva_lo_que_no_llega() {
        RecurringRule rule = service.create(as(WorkspaceRole.EDITOR), command("50", 5, "2026-12-01", true, false)).block();
        run();
        assertThat(ledger.movements()).isEmpty();

        RecurringRule edited = service.update(as(WorkspaceRole.EDITOR), rule.id(), command("60", 5, "2026-12-01", null, null)).block();
        assertThat(edited.active()).isFalse();
        assertThat(edited.estimated()).isTrue();

        service.update(as(WorkspaceRole.EDITOR), rule.id(), command("60", 5, "2026-12-01", null, true)).block();
        run();
        assertThat(ledger.movements()).hasSize(1);
    }

    @Test
    void al_editarla_avisa_de_lo_que_cambio_a_lo_que_esta_por_confirmar() {
        RecurringRule rule = create(5, "2026-12-01");
        UUID salary = UUID.randomUUID();
        UUID bank = UUID.randomUUID();
        service.update(as(WorkspaceRole.EDITOR), rule.id(), new RecurringRuleCommand("Sueldo", "INCOME", new BigDecimal("80"), bank, salary, 5,
                null, LocalDate.parse("2026-12-01"), null, null, null)).block();

        assertThat(ledger.updatedPrefix).isEqualTo("rule:" + rule.id() + ":");
        assertThat(ledger.updates).containsExactly(List.of(
                new ScheduledData("EXPENSE", new BigDecimal("50"), account, category, "Gimnasio"),
                new ScheduledData("INCOME", new BigDecimal("80"), bank, salary, "Sueldo")));
    }

    @Test
    void borrar_la_regla_conserva_lo_generado_y_no_genera_mas() {
        RecurringRule rule = create(5, "2026-12-01");
        run();
        service.delete(as(WorkspaceRole.EDITOR), rule.id()).block();
        clock.advance(Duration.ofDays(60));

        assertThat(run()).isZero();
        assertThat(ledger.movements()).hasSize(1);
        assertThat(service.list(as(WorkspaceRole.VIEWER)).collectList().block()).isEmpty();
    }

    @Test
    void no_guarda_una_regla_con_referencias_invalidas() {
        ledger.invalidReferences = new ValidationException("accountId", "no existe");
        Expect.thrown(ValidationException.class, () -> create(5, "2026-12-01"));
        assertThat(service.list(as(WorkspaceRole.VIEWER)).collectList().block()).isEmpty();
    }

    @Test
    void al_editar_acepta_la_categoria_que_ya_tenia() {
        RecurringRule rule = create(5, "2026-12-01");
        assertThat(ledger.keptCategory).isNull();
        service.update(as(WorkspaceRole.EDITOR), rule.id(), command("60", 5, "2026-12-01", null, null)).block();
        assertThat(ledger.keptCategory).isEqualTo(category);
    }

    @Test
    void valida_tipo_cuenta_y_categoria() {
        assertThat(field(new RecurringRuleCommand("x", "TRANSFER", BigDecimal.TEN, account, category, 5, null, LocalDate.EPOCH, null, null, null))).isEqualTo("type");
        assertThat(field(new RecurringRuleCommand("x", "EXPENSE", BigDecimal.TEN, null, category, 5, null, LocalDate.EPOCH, null, null, null))).isEqualTo("accountId");
        assertThat(field(new RecurringRuleCommand("x", "EXPENSE", BigDecimal.TEN, account, null, 5, null, LocalDate.EPOCH, null, null, null))).isEqualTo("categoryId");
    }

    private String field(RecurringRuleCommand command) {
        return Expect.thrown(ValidationException.class, () -> service.create(as(WorkspaceRole.EDITOR), command).block()).field();
    }

    @Test
    void exige_editor_para_escribir_y_no_ve_reglas_de_otro_espacio() {
        RecurringRule rule = create(5, "2026-12-01");
        RecurringRuleCommand c = command("50", 5, "2026-12-01", null, null);
        Expect.thrown(ForbiddenException.class, () -> service.create(as(WorkspaceRole.VIEWER), c).block());
        Expect.thrown(ForbiddenException.class, () -> service.update(as(WorkspaceRole.VIEWER), rule.id(), c).block());
        Expect.thrown(ForbiddenException.class, () -> service.delete(as(WorkspaceRole.VIEWER), rule.id()).block());

        WorkspaceId ws2 = new WorkspaceId(UUID.randomUUID());
        zones.put(ws2, "America/Lima");
        WorkspaceAccess other = new WorkspaceAccess(ws2, ownerId, WorkspaceRole.OWNER);
        assertThat(service.list(other).collectList().block()).isEmpty();
        Expect.thrown(NotFoundException.class, () -> service.update(other, rule.id(), c).block());
        Expect.thrown(NotFoundException.class, () -> service.delete(other, rule.id()).block());
    }

    @Test
    void la_cuenta_esta_en_uso_solo_si_la_regla_sigue_generando_y_la_categoria_siempre() {
        RecurringRule rule = create(5, "2026-12-01");
        assertThat(usage.isAccountInUse(ws, account).block()).isTrue();
        assertThat(usage.isAccountInUse(ws, UUID.randomUUID()).block()).isFalse();

        service.update(as(WorkspaceRole.EDITOR), rule.id(), command("50", 5, "2026-12-01", null, false)).block();
        assertThat(usage.isAccountInUse(ws, account).block()).isFalse();
        assertThat(usage.isCategoryInUse(ws, category).block()).isTrue();
    }

    @Test
    void un_espacio_con_siglos_de_atraso_no_deja_a_otro_sin_sus_fijos() {
        RecurringRule old = create(5, "2026-12-01");
        rules.advance(old, LocalDate.parse("1900-01-05")).block();
        WorkspaceId other = new WorkspaceId(UUID.randomUUID());
        zones.put(other, "America/Lima");
        service.create(new WorkspaceAccess(other, ownerId, WorkspaceRole.OWNER), command("70", 6, "2026-12-01", null, null)).block();

        assertThat(run()).isEqualTo(GenerateDueTransactionsService.MAX_PERIODS_PER_RULE + 1);
        assertThat(ledger.movements()).extracting(NewTransaction::amount).contains(new BigDecimal("70"));
        assertThat(rules.get(old.id()).nextRun()).isEqualTo("1901-01-05");
        assertThat(run()).isEqualTo(GenerateDueTransactionsService.MAX_PERIODS_PER_RULE);   // lo demás sigue después
    }

    @Test
    void un_espacio_admite_200_fijos() {
        for (int i = 0; i < RecurringRule.MAX_PER_SPACE; i++) {
            create(5, "2026-12-01");
        }
        assertThat(Expect.thrown(BusinessRuleException.class, () -> create(5, "2026-12-01")).code()).isEqualTo("TOO_MANY_RULES");
    }

    @Test
    void una_semanal_anota_cada_semana_y_el_dia_llega_como_texto() {
        RecurringRuleCommand weekly = new RecurringRuleCommand("Medicinas", "EXPENSE", new BigDecimal("400"), account, category, null,
                "monday", LocalDate.parse("2026-12-01"), null, null, null);
        RecurringRule rule = service.create(as(WorkspaceRole.EDITOR), weekly).block();
        rules.advance(rule, LocalDate.parse("2026-11-30")).block();

        run();
        run();
        assertThat(ledger.movements()).extracting(m -> m.date().toString()).containsExactly("2026-11-30", "2026-12-07");
        assertThat(field(new RecurringRuleCommand("x", "EXPENSE", BigDecimal.TEN, account, category, null, "LUNES", LocalDate.EPOCH, null,
                null, null))).isEqualTo("dayOfWeek");
    }
}
