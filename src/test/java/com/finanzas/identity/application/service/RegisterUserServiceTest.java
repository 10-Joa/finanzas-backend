package com.finanzas.identity.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.identity.application.port.in.AuthSession;
import com.finanzas.identity.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import com.finanzas.identity.api.WorkspaceCreatedEvent;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.identity.support.Expect;
import com.finanzas.identity.support.FakePasswordHasher;
import com.finanzas.identity.support.FakeTokenIssuer;
import com.finanzas.identity.support.InMemoryEmailVerificationTokenRepository;
import com.finanzas.identity.support.InMemoryMembershipRepository;
import com.finanzas.identity.support.InMemoryRefreshTokenRepository;
import com.finanzas.identity.support.InMemoryUserRepository;
import com.finanzas.identity.support.InMemoryWorkspaceRepository;
import com.finanzas.identity.support.PassThroughTransactionRunner;
import com.finanzas.identity.support.RecordingEmailPort;
import com.finanzas.identity.support.RecordingEventPublisher;
import com.finanzas.identity.support.SequentialOpaqueTokens;
import com.finanzas.identity.support.TestClock;
import com.finanzas.identity.support.TestProperties;
import com.finanzas.shared.application.RequestLanguage;
import com.finanzas.shared.application.UsageStore;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.ValidationException;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class RegisterUserServiceTest {

    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryWorkspaceRepository workspaces = new InMemoryWorkspaceRepository();
    private final InMemoryMembershipRepository memberships = new InMemoryMembershipRepository();
    private final InMemoryRefreshTokenRepository refreshTokens = new InMemoryRefreshTokenRepository();
    private final SessionIssuer sessions = new SessionIssuer(new FakeTokenIssuer(), new SequentialOpaqueTokens(),
            refreshTokens, TestProperties.defaults(), new TestClock());
    private final RecordingEventPublisher events = new RecordingEventPublisher();
    private final RecordingEmailPort emails = new RecordingEmailPort();
    private final EmailVerificationSender verification = new EmailVerificationSender(new InMemoryEmailVerificationTokenRepository(),
            new SequentialOpaqueTokens(), emails, TestProperties.defaults(), new TestClock(), new EmailQuota(TestProperties.defaults(), new TestClock(), UsageStore.NONE));
    private final RegisterUserService service = new RegisterUserService(users, workspaces, memberships,
            new FakePasswordHasher(), sessions, new PassThroughTransactionRunner(), TestProperties.defaults(),
            events, new TestClock(), verification);

    private RegisterUserCommand command(String email, String password, String timezone, String currency) {
        return new RegisterUserCommand("Ana Torres", email, password, timezone, currency, true);
    }

    @Test
    void registra_usuario_con_su_espacio_propio_como_dueno_y_abre_sesion() {
        AuthSession session = service.register(command("  Ana@Correo.com ", "MiClave2026", "America/Bogota", "usd")).block();

        assertThat(session.user().email()).isEqualTo("ana@correo.com");
        assertThat(session.accessToken()).isNotNull();
        assertThat(session.refreshToken()).isEqualTo("tok-1");
        assertThat(session.expiresInSeconds()).isEqualTo(900L);
        assertThat(users.all()).hasSize(1);
        assertThat(users.all().get(0).passwordHash()).isEqualTo("h:MiClave2026");
        Workspace ws = workspaces.all().get(0);
        assertThat(ws.name()).isEqualTo("Mis finanzas");
        assertThat(ws.baseCurrency().getCurrencyCode()).isEqualTo("USD");
        assertThat(ws.timezone().getId()).isEqualTo("America/Bogota");
        assertThat(memberships.all()).hasSize(1);
        assertThat(memberships.all().get(0).role()).isEqualTo(Role.OWNER);
        assertThat(memberships.all().get(0).workspaceId()).isEqualTo(ws.id());
        assertThat(refreshTokens.activeCount(users.all().get(0).id())).isEqualTo(1L);
    }

    @Test
    void quien_no_quiere_un_espacio_por_defecto_nace_sin_ninguno() {
        AuthSession session = service.register(new RegisterUserCommand("Ana", "ana@correo.com", "MiClave2026", null, null, false)).block();
        assertThat(session.accessToken()).isNotNull();
        assertThat(users.all()).hasSize(1);
        assertThat(workspaces.all()).isEmpty();
        assertThat(memberships.all()).isEmpty();
        assertThat(events.published()).isEmpty();
        assertThat(emails.sent()).hasSize(1);
    }

    @Test
    void publica_el_evento_de_espacio_creado_para_que_otros_modulos_creen_sus_datos_iniciales() {
        service.register(command("ana@correo.com", "MiClave2026", "America/Bogota", "usd")).block();

        assertThat(events.published()).hasSize(1);
        WorkspaceCreatedEvent event = (WorkspaceCreatedEvent) events.published().get(0);
        assertThat(event.workspaceId()).isEqualTo(workspaces.all().get(0).id());
        assertThat(event.ownerId()).isEqualTo(users.all().get(0).id());
        assertThat(event.baseCurrency()).isEqualTo("USD");
    }

    @Test
    void si_el_oyente_del_evento_falla_el_registro_no_se_deshace() {
        events.failWhenPublishing();
        AuthSession session = service.register(command("ana@correo.com", "MiClave2026", null, null)).block();
        assertThat(session.accessToken()).isNotNull();
        assertThat(users.all()).hasSize(1);
    }

    @Test
    void la_cuenta_nace_sin_confirmar_y_sale_el_correo_sin_el_nombre_que_se_escribio() {
        AuthSession session = service.register(command("ana@correo.com", "MiClave2026", null, null)).block();
        assertThat(session.user().emailVerified()).isFalse();
        assertThat(emails.sent()).singleElement().satisfies(mail -> {
            assertThat(mail.to()).isEqualTo("ana@correo.com");
            assertThat(mail.text()).contains("http://localhost:4200/verify-email#token=").contains("24 horas").doesNotContain("Ana Torres");
        });
        Expect.thrown(ConflictException.class, () -> service.register(command("ana@correo.com", "MiClave2026", null, null)).block());
        assertThat(emails.sent()).hasSize(1);
    }

    @Test
    void si_el_correo_no_sale_la_cuenta_se_crea_igual() {
        EmailVerificationSender broken = new EmailVerificationSender(new InMemoryEmailVerificationTokenRepository(), new SequentialOpaqueTokens(),
                message -> Mono.error(new IllegalStateException("sin servidor")), TestProperties.defaults(), new TestClock(),
                new EmailQuota(TestProperties.defaults(), new TestClock(), UsageStore.NONE));
        RegisterUserService unlucky = new RegisterUserService(users, workspaces, memberships, new FakePasswordHasher(), sessions,
                new PassThroughTransactionRunner(), TestProperties.defaults(), events, new TestClock(), broken);
        assertThat(unlucky.register(command("ana@correo.com", "MiClave2026", null, null)).block().accessToken()).isNotNull();
    }

    @Test
    void agotado_el_cupo_del_dia_la_cuenta_se_crea_pero_no_sale_el_correo() {
        int daily = TestProperties.defaults().dailyEmails();
        int quota = daily - daily / 7;   // el resto se guarda para los avisos de eliminación
        for (int i = 0; i < quota + 3; i++) {
            assertThat(service.register(command("ana" + i + "@correo.com", "MiClave2026", null, null)).block().accessToken()).isNotNull();
        }
        assertThat(users.all()).hasSize(quota + 3);
        assertThat(emails.sent()).hasSize(quota);
    }

    @Test
    void sin_verificacion_la_cuenta_nace_confirmada_y_no_sale_ningun_correo() {
        IdentityProperties d = TestProperties.defaults();
        IdentityProperties off = new IdentityProperties(d.jwtPrivateKeyLocation(), d.jwtPublicKeyLocation(), false, d.jwtIssuer(), d.accessTokenTtl(),
                d.refreshTokenTtl(), d.refreshGrace(), d.resetTokenTtl(), false, d.verificationTokenTtl(), d.defaultBaseCurrency(), d.defaultTimezone(),
                d.maxLoginAttempts(), d.lockDuration(), d.maxSessions(), d.dailyEmails(), d.deletionGrace(), d.frontendUrl());
        RegisterUserService testing = new RegisterUserService(users, workspaces, memberships, new FakePasswordHasher(), sessions,
                new PassThroughTransactionRunner(), off, events, new TestClock(), verification);
        assertThat(testing.register(command("ana@correo.com", "MiClave2026", null, null)).block().user().emailVerified()).isTrue();
        assertThat(emails.sent()).isEmpty();
    }

    @Test
    void un_registro_rechazado_no_publica_el_evento() {
        service.register(command("ana@correo.com", "MiClave2026", null, null)).block();
        Expect.thrown(ConflictException.class, () -> service.register(command("ana@correo.com", "OtraClave2026", null, null)).block());
        assertThat(events.published()).hasSize(1);
    }

    @Test
    void sin_moneda_ni_zona_usa_los_valores_por_defecto() {
        service.register(command("ana@correo.com", "MiClave2026", null, "")).block();
        Workspace ws = workspaces.all().get(0);
        assertThat(ws.baseCurrency().getCurrencyCode()).isEqualTo("PEN");
        assertThat(ws.timezone().getId()).isEqualTo("America/Lima");
    }

    @Test
    void rechaza_un_correo_repetido_sin_distinguir_mayusculas() {
        service.register(command("ana@correo.com", "MiClave2026", null, null)).block();
        ConflictException e = Expect.thrown(ConflictException.class,
                () -> service.register(command("ANA@CORREO.COM", "OtraClave2026", null, null)).block());
        assertThat(e.code()).isEqualTo("AUTH_EMAIL_TAKEN");
        assertThat(users.all()).hasSize(1);
    }

    @Test
    void rechaza_contrasena_corta_correo_invalido_zona_y_moneda_invalidas() {
        assertThat(Expect.thrown(ValidationException.class, () -> service.register(command("ana@correo.com", "corta", null, null)).block()).field()).isEqualTo("password");
        assertThat(Expect.thrown(ValidationException.class, () -> service.register(command("no-es-correo", "MiClave2026", null, null)).block()).field()).isEqualTo("email");
        assertThat(Expect.thrown(ValidationException.class, () -> service.register(command("ana@correo.com", "MiClave2026", "Marte/Olimpo", null)).block()).field()).isEqualTo("timezone");
        assertThat(Expect.thrown(ValidationException.class, () -> service.register(command("ana@correo.com", "MiClave2026", null, "XXX1")).block()).field()).isEqualTo("baseCurrency");
        assertThat(users.all()).isEmpty();
    }

    @Test
    void quien_se_registra_en_ingles_lo_guarda_en_su_cuenta_y_recibe_asi_el_correo() {
        AuthSession session = service.register(command("ana@correo.com", "MiClave2026", null, null))
                .contextWrite(context -> RequestLanguage.write(context, "en-GB,en;q=0.9")).block();
        assertThat(session.user().locale()).isEqualTo("en-US");
        assertThat(workspaces.all().getFirst().name()).isEqualTo("My finances");
        assertThat(emails.sent().getFirst().subject()).isEqualTo("Confirm your email");
    }

    @Test
    void sin_decir_el_idioma_nace_en_espanol() {
        assertThat(service.register(command("ana@correo.com", "MiClave2026", null, null)).block().user().locale()).isEqualTo("es-PE");
        assertThat(emails.sent().getFirst().subject()).isEqualTo("Confirma tu correo");
    }
}
