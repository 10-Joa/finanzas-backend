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
import com.finanzas.savings.application.port.in.ContributionCommand;
import com.finanzas.savings.domain.Contribution;
import com.finanzas.savings.domain.CoverAsset;
import com.finanzas.savings.domain.GoalDraft;
import com.finanzas.savings.domain.GoalProgress;
import com.finanzas.savings.domain.SavingsGoal;
import com.finanzas.savings.support.FakeSavingsLedger;
import com.finanzas.savings.support.InMemoryGoals;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.TooManyRequestsException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.AlwaysVerified;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Currency;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class ForecastAndCoverServicesTest {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    private final TestClock clock = new TestClock();   // 2026-12-07 10:00 en Lima
    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final InMemoryGoals store = new InMemoryGoals();
    private final PassThroughTransactionRunner tx = new PassThroughTransactionRunner();
    private final WorkspaceSettingsProvider settings = id -> Mono.just(new WorkspaceSettings(id, Currency.getInstance("PEN"),
            ZoneId.of("America/Lima"), DayOfWeek.MONDAY, CardCriterion.ON_PAYMENT));
    private final GoalForecastService forecast = new GoalForecastService(store, store, settings, clock);
    private final RecordingEventPublisher changeEvents = new RecordingEventPublisher();
    private final ChangeLog changes = new ChangeLog(changeEvents, tx, clock);
    private final GoalCoverService covers = new GoalCoverService(store, store, tx, changes, clock, new AlwaysVerified());
    private final ContributionsService contributions = new ContributionsService(store, store, new FakeSavingsLedger(), settings, tx, clock, changes);
    private final WorkspaceAccess editor = as(WorkspaceRole.EDITOR);
    private final WorkspaceAccess viewer = as(WorkspaceRole.VIEWER);
    private final WorkspaceAccess stranger = new WorkspaceAccess(new WorkspaceId(UUID.randomUUID()), new UserId(UUID.randomUUID()), WorkspaceRole.OWNER);
    private final UUID goal = store.save(SavingsGoal.create(ws, new GoalDraft("Viaje", null, new BigDecimal("1200"), null, null, null,
            null, null, null, null), Currency.getInstance("PEN"), Instant.EPOCH)).block().id();

    private WorkspaceAccess as(WorkspaceRole role) {
        return new WorkspaceAccess(ws, new UserId(UUID.randomUUID()), role);
    }

    private Contribution add(String amount, String date) {
        return contributions.add(editor, goal, new ContributionCommand(new BigDecimal(amount), LocalDate.parse(date), null, null, null, null), null).block();
    }

    private BigDecimal saved() {
        return store.findById(ws, goal).block().saved();
    }

    @Test
    void el_promedio_cuenta_solo_los_ultimos_seis_meses() {
        add("600", "2026-12-07");
        add("300", "2026-07-01");
        add("300", "2026-06-30");
        GoalProgress p = forecast.progress(viewer, goal).block();
        assertThat(p.saved()).isEqualByComparingTo("1200");
        assertThat(p.averageMonthly()).isEqualByComparingTo("150");
        assertThat(forecast.terms(viewer, goal, null).block().averageMonthly()).isEqualByComparingTo("150");
        assertThat(forecast.simulate(viewer, goal, BigDecimal.TEN).block().months()).isZero();
    }

    @Test
    void no_ve_metas_de_otro_espacio() {
        Expect.thrown(NotFoundException.class, () -> forecast.progress(stranger, goal).block());
        Expect.thrown(NotFoundException.class, () -> covers.upload(stranger, goal, Mono.just(PNG)).block());
        Expect.thrown(NotFoundException.class, () -> contributions.delete(stranger, goal, UUID.randomUUID()).block());
        covers.upload(editor, goal, Mono.just(PNG)).block();
        Expect.thrown(NotFoundException.class, () -> covers.download(stranger, goal).block());
    }

    @Test
    void sube_reemplaza_y_descarga_la_foto() {
        Expect.thrown(NotFoundException.class, () -> covers.download(viewer, goal).block());
        UUID first = covers.upload(editor, goal, Mono.just(PNG)).block().coverAssetId();
        UUID second = covers.upload(editor, goal, Mono.just(JPEG)).block().coverAssetId();
        assertThat(second).isNotNull().isNotEqualTo(first);
        CoverAsset file = covers.download(viewer, goal).block();
        assertThat(file.id()).isEqualTo(second);
        assertThat(file.mime()).isEqualTo("image/jpeg");
        assertThat(file.content()).isEqualTo(JPEG);
    }

    @Test
    void quita_la_foto() {
        covers.upload(editor, goal, Mono.just(PNG)).block();
        Expect.thrown(ForbiddenException.class, () -> covers.remove(viewer, goal).block());
        Expect.thrown(NotFoundException.class, () -> covers.remove(stranger, goal).block());
        assertThat(covers.download(viewer, goal).block()).isNotNull();

        covers.remove(editor, goal).block();

        Expect.thrown(NotFoundException.class, () -> covers.download(viewer, goal).block());
        Expect.thrown(NotFoundException.class, () -> covers.remove(editor, goal).block());
        assertThat(covers.upload(editor, goal, Mono.just(JPEG)).block().coverAssetId()).isNotNull();
    }

    @Test
    void una_foto_rechazada_no_deja_nada() {
        assertThat(Expect.thrown(ValidationException.class, () -> covers.upload(editor, goal, Mono.empty()).block()).field()).isEqualTo("file");
        assertThat(Expect.thrown(BusinessRuleException.class, () -> covers.upload(editor, goal, Mono.just(new byte[] {1, 2, 3})).block()).code())
                .isEqualTo("FILE_TYPE_NOT_ALLOWED");
        AtomicBoolean read = new AtomicBoolean();
        Mono<byte[]> content = Mono.fromSupplier(() -> {
            read.set(true);
            return PNG;
        });
        Expect.thrown(ForbiddenException.class, () -> covers.upload(viewer, goal, content).block());
        assertThat(read).isFalse();
        Expect.thrown(NotFoundException.class, () -> covers.download(viewer, goal).block());
    }

    @Test
    void borra_un_aporte_de_seguimiento() {
        Contribution wrong = add("300", "2026-12-01");
        Contribution good = add("100", "2026-12-01");
        Expect.thrown(ForbiddenException.class, () -> contributions.delete(viewer, goal, wrong.id()).block());
        contributions.delete(editor, goal, wrong.id()).block();
        assertThat(saved()).isEqualByComparingTo("100");
        Expect.thrown(NotFoundException.class, () -> contributions.delete(editor, goal, wrong.id()).block());

        Contribution withdrawal = add("-60", "2026-12-02");
        assertThat(Expect.thrown(ValidationException.class, () -> contributions.delete(editor, goal, good.id()).block()).field()).isEqualTo("contributionId");
        contributions.delete(editor, goal, withdrawal.id()).block();
        contributions.delete(editor, goal, good.id()).block();
        assertThat(saved()).isEqualByComparingTo("0");
    }

    @Test
    void un_aporte_real_o_de_otra_meta_no_se_borra_por_aqui() {
        Contribution real = store.save(ws, add("300", "2026-12-01").withTransaction(UUID.randomUUID())).block();
        assertThat(Expect.thrown(ValidationException.class, () -> contributions.delete(editor, goal, real.id()).block()).field()).isEqualTo("contributionId");
        Contribution tracked = add("5", "2026-12-01");
        UUID other = store.save(SavingsGoal.create(ws, new GoalDraft("Otra", null, null, null, null, null, null, null, null, null),
                Currency.getInstance("PEN"), Instant.EPOCH)).block().id();
        Expect.thrown(NotFoundException.class, () -> contributions.delete(editor, other, tracked.id()).block());
        assertThat(saved()).isEqualByComparingTo("305");
    }

    @Test
    void treinta_fotos_cada_diez_minutos_y_el_limite_va_antes_de_leer_el_archivo() {
        for (int i = 0; i < 30; i++) {
            covers.upload(editor, goal, Mono.just(PNG)).block();
        }
        AtomicBoolean read = new AtomicBoolean();
        Expect.thrown(TooManyRequestsException.class, () -> covers.upload(editor, goal, Mono.fromSupplier(() -> {
            read.set(true);
            return PNG;
        })).block());
        assertThat(read).isFalse();
        clock.advance(Duration.ofMinutes(11));
        covers.upload(editor, goal, Mono.just(PNG)).block();
    }
}
