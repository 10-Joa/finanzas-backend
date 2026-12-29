package com.finanzas.identity.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.adapter.out.security.InMemoryLoginAttemptTracker;
import com.finanzas.identity.application.port.out.SendEmailPort.EmailMessage;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.User;
import com.finanzas.identity.support.Expect;
import com.finanzas.identity.support.FakePasswordHasher;
import com.finanzas.identity.support.FakeTokenIssuer;
import com.finanzas.identity.support.InMemoryPasswordResetTokenRepository;
import com.finanzas.identity.support.InMemoryRefreshTokenRepository;
import com.finanzas.identity.support.InMemoryUserRepository;
import com.finanzas.identity.support.PassThroughTransactionRunner;
import com.finanzas.identity.support.RecordingEmailPort;
import com.finanzas.identity.support.SequentialOpaqueTokens;
import com.finanzas.identity.support.TestClock;
import com.finanzas.identity.support.TestProperties;
import com.finanzas.shared.application.UsageStore;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.TooManyRequestsException;
import com.finanzas.shared.domain.ValidationException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class PasswordRecoveryServiceTest {

    private final TestClock clock = new TestClock();
    private final EmailQuota quota = new EmailQuota(TestProperties.defaults(), clock, UsageStore.NONE);
    private final SequentialOpaqueTokens opaque = new SequentialOpaqueTokens();
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryRefreshTokenRepository refreshTokens = new InMemoryRefreshTokenRepository();
    private final InMemoryPasswordResetTokenRepository resetTokens = new InMemoryPasswordResetTokenRepository();
    private final RecordingEmailPort email = new RecordingEmailPort();
    private final FakePasswordHasher hasher = new FakePasswordHasher();
    private final SessionIssuer sessions = new SessionIssuer(new FakeTokenIssuer(), opaque, refreshTokens, TestProperties.defaults(), clock);
    private final ForgotPasswordService forgot = new ForgotPasswordService(users, resetTokens, opaque, email, quota, TestProperties.defaults(), clock, UsageStore.NONE);
    private final InMemoryLoginAttemptTracker attempts = new InMemoryLoginAttemptTracker(TestProperties.defaults(), clock);
    private final ResetPasswordService reset = new ResetPasswordService(resetTokens, users, refreshTokens, hasher, opaque,
            new PassThroughTransactionRunner(), clock, attempts);
    private final ChangePasswordService change = new ChangePasswordService(resetTokens, users, refreshTokens, hasher,
            new PassThroughTransactionRunner(), clock, attempts);

    private User existingUser() {
        User user = User.register(new EmailAddress("ana@correo.com"), FakePasswordHasher.hashOf("MiClave2026"), "Ana Torres");
        users.save(user).block();
        return user;
    }

    private String tokenFromEmail() {
        return tokenIn(email.sent().get(0));
    }

    private static String tokenIn(EmailMessage message) {
        String body = message.text();
        int start = body.indexOf("#token=") + "#token=".length();
        int end = body.indexOf('\n', start);
        return body.substring(start, end);
    }

    @Test
    void forgot_envia_el_enlace_con_el_token_al_correo_registrado() {
        existingUser();
        forgot.requestReset("ANA@correo.com").block();

        assertThat(email.sent()).hasSize(1);
        EmailMessage message = email.sent().get(0);
        assertThat(message.to()).isEqualTo("ana@correo.com");
        assertThat(message.text()).contains("http://localhost:4200/reset-password#token=").doesNotContain("Ana Torres");
        assertThat(message.html()).doesNotContain("Ana Torres");
        assertThat(resetTokens.count()).isEqualTo(1);
    }

    @Test
    void forgot_siempre_termina_bien_aunque_el_correo_no_exista_o_sea_invalido() {
        existingUser();
        forgot.requestReset("nadie@correo.com").block();
        forgot.requestReset("no-es-correo").block();
        assertThat(email.sent()).isEmpty();
        assertThat(resetTokens.count()).isEqualTo(0);
    }

    /** Esperar al correo haría que la respuesta tardara más cuando la cuenta existe. */
    @Test
    void forgot_responde_sin_esperar_a_que_salga_el_correo() {
        existingUser();
        ForgotPasswordService slow = new ForgotPasswordService(users, resetTokens, opaque, message -> Mono.never(), quota, TestProperties.defaults(), clock, UsageStore.NONE);
        slow.requestReset("ana@correo.com").block(Duration.ofSeconds(2));
        assertThat(resetTokens.count()).isEqualTo(1);
    }

    @Test
    void forgot_no_revela_que_el_correo_fallo() {
        existingUser();
        ForgotPasswordService broken = new ForgotPasswordService(users, resetTokens, opaque, message -> Mono.error(new IllegalStateException("smtp caído")),
                quota, TestProperties.defaults(), clock, UsageStore.NONE);
        broken.requestReset("ana@correo.com").block();
        assertThat(resetTokens.count()).isEqualTo(1);
    }

    @Test
    void forgot_no_llena_el_correo_de_nadie() {
        existingUser();
        for (int i = 0; i < 8; i++) {
            forgot.requestReset("ANA@correo.com").block();
        }
        assertThat(resetTokens.count()).isEqualTo(5);
        clock.advance(Duration.ofHours(1));
        forgot.requestReset("ana@correo.com").block();
        assertThat(resetTokens.count()).isEqualTo(6);
    }

    @Test
    void forgot_tampoco_en_todo_un_dia() {
        existingUser();
        for (int hour = 0; hour < 24; hour++) {
            forgot.requestReset("ana@correo.com").block();
            forgot.requestReset("ana@correo.com").block();
            clock.advance(Duration.ofMinutes(59));
        }
        assertThat(resetTokens.count()).isEqualTo(ForgotPasswordService.MAX_PER_EMAIL_DAILY);
    }

    @Test
    void entre_todos_no_se_gastan_los_correos_del_proveedor() {
        for (int i = 0; i < EmailQuota.MAX_RECOVERIES + 5; i++) {
            users.save(User.register(new EmailAddress("p" + i + "@correo.com"), FakePasswordHasher.hashOf("MiClave2026"), "Persona")).block();
            forgot.requestReset("p" + i + "@correo.com").block();
        }
        assertThat(resetTokens.count()).isEqualTo(EmailQuota.MAX_RECOVERIES);
    }

    @Test
    void reset_cambia_la_contrasena_anula_el_token_y_cierra_las_sesiones() {
        User user = existingUser();
        sessions.open(user).block();
        forgot.requestReset("ana@correo.com").block();
        String token = tokenFromEmail();

        reset.reset(token, "NuevaClave2026").block();

        assertThat(users.all().get(0).passwordHash()).isEqualTo("h:NuevaClave2026");
        assertThat(refreshTokens.activeCount(user.id())).isEqualTo(0L);
        NotFoundException reused = Expect.thrown(NotFoundException.class, () -> reset.reset(token, "OtraClave2026").block());
        assertThat(reused.code()).isEqualTo("TOKEN_INVALID_OR_EXPIRED");
    }

    @Test
    void restablecerla_quita_el_bloqueo_del_inicio_de_sesion() {
        existingUser();
        for (int i = 0; i < 4; i++) {
            attempts.tryAcquire("ana@correo.com");
        }
        assertThat(attempts.tryAcquire("ana@correo.com")).isPresent();
        forgot.requestReset("ana@correo.com").block();
        reset.reset(tokenFromEmail(), "NuevaClave2026").block();
        assertThat(attempts.tryAcquire("ana@correo.com")).isEmpty();
    }

    @Test
    void cambiar_la_contrasena_quita_el_bloqueo_pero_fallar_la_actual_no() {
        User user = existingUser();
        while (attempts.tryAcquire("ana@correo.com").isEmpty()) {
            // hasta bloquear el inicio de sesión
        }
        Expect.thrown(BusinessRuleException.class, () -> change.change(user.id(), "ClaveEquivocada", "NuevaClave2026").block());
        assertThat(attempts.tryAcquire("ana@correo.com")).isPresent();

        change.change(user.id(), "MiClave2026", "NuevaClave2026").block();
        assertThat(attempts.tryAcquire("ana@correo.com")).isEmpty();
    }

    @Test
    void al_cambiar_la_contrasena_los_enlaces_pendientes_dejan_de_servir() {
        User user = existingUser();
        forgot.requestReset("ana@correo.com").block();
        String first = tokenFromEmail();
        change.change(user.id(), "MiClave2026", "NuevaClave2026").block();
        Expect.thrown(NotFoundException.class, () -> reset.reset(first, "Intruso2026").block());

        forgot.requestReset("ana@correo.com").block();
        forgot.requestReset("ana@correo.com").block();
        String second = tokenIn(email.sent().get(1));
        reset.reset(tokenIn(email.sent().get(2)), "OtraClave2026").block();
        Expect.thrown(NotFoundException.class, () -> reset.reset(second, "Intruso2026").block());
    }

    @Test
    void recuperar_la_contrasena_confirma_el_correo_pero_cambiarla_no() {
        User user = existingUser();
        change.change(user.id(), "MiClave2026", "NuevaClave2026").block();
        assertThat(users.findById(user.id()).block().isEmailVerified()).isFalse();
        forgot.requestReset("ana@correo.com").block();
        reset.reset(tokenFromEmail(), "OtraClave2026").block();
        assertThat(users.findById(user.id()).block().isEmailVerified()).isTrue();
    }

    @Test
    void no_deja_adivinar_la_contrasena_actual() {
        User user = existingUser();
        for (int i = 0; i < 10; i++) {
            Expect.thrown(BusinessRuleException.class, () -> change.change(user.id(), "Otra12345", "NuevaClave2026").block());
        }
        Expect.thrown(TooManyRequestsException.class, () -> change.change(user.id(), "MiClave2026", "NuevaClave2026").block());
    }

    @Test
    void reset_con_token_vencido_o_inexistente_responde_igual() {
        existingUser();
        forgot.requestReset("ana@correo.com").block();
        String token = tokenFromEmail();
        clock.advance(Duration.ofMinutes(16));

        assertThat(Expect.thrown(NotFoundException.class, () -> reset.reset(token, "NuevaClave2026").block()).code()).isEqualTo("TOKEN_INVALID_OR_EXPIRED");
        assertThat(Expect.thrown(NotFoundException.class, () -> reset.reset("inventado", "NuevaClave2026").block()).code()).isEqualTo("TOKEN_INVALID_OR_EXPIRED");
    }

    @Test
    void reset_valida_la_contrasena_nueva() {
        existingUser();
        Expect.thrown(ValidationException.class, () -> reset.reset("cualquiera", "corta").block());
    }

    @Test
    void change_exige_la_contrasena_actual_y_al_cambiar_anula_los_refresh_tokens() {
        User user = existingUser();
        sessions.open(user).block();

        BusinessRuleException wrong = Expect.thrown(BusinessRuleException.class, () -> change.change(user.id(), "ClaveEquivocada", "NuevaClave2026").block());
        assertThat(wrong.code()).isEqualTo("CURRENT_PASSWORD_INCORRECT");
        assertThat(refreshTokens.activeCount(user.id())).isEqualTo(1L);

        change.change(user.id(), "MiClave2026", "NuevaClave2026").block();
        assertThat(users.all().get(0).passwordHash()).isEqualTo("h:NuevaClave2026");
        assertThat(refreshTokens.activeCount(user.id())).isEqualTo(0L);
    }
}
