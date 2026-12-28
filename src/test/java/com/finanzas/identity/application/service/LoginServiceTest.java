package com.finanzas.identity.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.adapter.out.security.InMemoryLoginAttemptTracker;
import com.finanzas.identity.application.port.in.AuthSession;
import com.finanzas.identity.application.port.in.LoginUseCase.LoginCommand;
import com.finanzas.identity.domain.AccentColor;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.User;
import com.finanzas.identity.support.Expect;
import com.finanzas.identity.support.FakePasswordHasher;
import com.finanzas.identity.support.FakeTokenIssuer;
import com.finanzas.identity.support.InMemoryRefreshTokenRepository;
import com.finanzas.identity.support.InMemoryUserRepository;
import com.finanzas.identity.support.PassThroughTransactionRunner;
import com.finanzas.identity.support.SequentialOpaqueTokens;
import com.finanzas.identity.support.TestClock;
import com.finanzas.identity.support.TestProperties;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.TooManyRequestsException;
import com.finanzas.shared.domain.UnauthorizedException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class LoginServiceTest {

    private final TestClock clock = new TestClock();
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryRefreshTokenRepository refreshTokens = new InMemoryRefreshTokenRepository();
    private final SessionIssuer sessions = new SessionIssuer(new FakeTokenIssuer(), new SequentialOpaqueTokens(),
            refreshTokens, TestProperties.defaults(), clock);
    private final LoginService service = new LoginService(users, new FakePasswordHasher(),
            new InMemoryLoginAttemptTracker(TestProperties.defaults(), clock), sessions, new PassThroughTransactionRunner());

    private User existingUser() {
        User user = User.register(new EmailAddress("ana@correo.com"), FakePasswordHasher.hashOf("MiClave2026"), "Ana Torres");
        users.save(user).block();
        return user;
    }

    private void expectInvalidCredentials(String email, String password) {
        UnauthorizedException e = Expect.thrown(UnauthorizedException.class, () -> service.login(new LoginCommand(email, password)).block());
        assertThat(e.code()).isEqualTo("AUTH_INVALID_CREDENTIALS");
    }

    @Test
    void inicia_sesion_con_credenciales_correctas_sin_distinguir_mayusculas_del_correo() {
        User user = existingUser();
        AuthSession session = service.login(new LoginCommand(" ANA@correo.com", "MiClave2026")).block();
        assertThat(session.user().id()).isEqualTo(user.id());
        assertThat(session.refreshToken()).isEqualTo("tok-1");
        assertThat(refreshTokens.activeCount(user.id())).isEqualTo(1L);
    }

    @Test
    void contrasena_incorrecta_correo_inexistente_y_correo_mal_formado_responden_igual() {
        existingUser();
        expectInvalidCredentials("ana@correo.com", "ClaveIncorrecta");
        expectInvalidCredentials("nadie@correo.com", "MiClave2026");
        expectInvalidCredentials("no-es-un-correo", "MiClave2026");
    }

    @Test
    void exige_contrasena() {
        existingUser();
        Expect.thrown(ValidationException.class, () -> service.login(new LoginCommand("ana@correo.com", "")).block());
    }

    @Test
    void una_cuenta_deshabilitada_no_entra() {
        User disabled = new User(new UserId(UUID.randomUUID()), new EmailAddress("baja@correo.com"),
                FakePasswordHasher.hashOf("MiClave2026"), "Baja", "es-PE", clock.instant(), null, null, AccentColor.GREEN);
        users.save(disabled).block();
        ForbiddenException e = Expect.thrown(ForbiddenException.class, () -> service.login(new LoginCommand("baja@correo.com", "MiClave2026")).block());
        assertThat(e.code()).isEqualTo("AUTH_ACCOUNT_DISABLED");
    }

    @Test
    void bloquea_tras_3_fallos_seguidos_y_se_libera_con_el_tiempo() {
        existingUser();
        for (int i = 0; i < 3; i++) {
            expectInvalidCredentials("ana@correo.com", "mal");
        }
        TooManyRequestsException blocked = Expect.thrown(TooManyRequestsException.class,
                () -> service.login(new LoginCommand("ana@correo.com", "MiClave2026")).block());
        assertThat(blocked.code()).isEqualTo("AUTH_TOO_MANY_ATTEMPTS");
        assertThat(blocked.retryAfterSeconds() > 0).isTrue();

        clock.advance(Duration.ofMinutes(16));
        assertThat(service.login(new LoginCommand("ana@correo.com", "MiClave2026")).block().accessToken()).isNotNull();
    }

    @Test
    void si_la_contrasena_cambia_mientras_se_comprueba_la_anterior_no_entra() {
        User user = existingUser();
        FakePasswordHasher slow = new FakePasswordHasher() {
            @Override
            public Mono<Boolean> matches(String raw, String hash) {
                return super.matches(raw, hash).delayUntil(ok -> users.updatePasswordHash(user.id(), hashOf("NuevaClave2026")));
            }
        };
        LoginService racing = new LoginService(users, slow, new InMemoryLoginAttemptTracker(TestProperties.defaults(), clock), sessions,
                new PassThroughTransactionRunner());
        assertThat(Expect.thrown(UnauthorizedException.class, () -> racing.login(new LoginCommand("ana@correo.com", "MiClave2026")).block()).code())
                .isEqualTo("AUTH_INVALID_CREDENTIALS");
        assertThat(refreshTokens.activeCount(user.id())).isZero();
    }

    @Test
    void un_inicio_correcto_reinicia_el_conteo_de_fallos() {
        existingUser();
        expectInvalidCredentials("ana@correo.com", "mal");
        expectInvalidCredentials("ana@correo.com", "mal");
        service.login(new LoginCommand("ana@correo.com", "MiClave2026")).block();
        expectInvalidCredentials("ana@correo.com", "mal");
        expectInvalidCredentials("ana@correo.com", "mal");
        // 2 fallos nuevos (no 4): todavía no está bloqueado
        assertThat(service.login(new LoginCommand("ana@correo.com", "MiClave2026")).block().accessToken()).isNotNull();
    }
}
