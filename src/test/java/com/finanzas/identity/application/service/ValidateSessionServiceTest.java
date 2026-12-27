package com.finanzas.identity.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.adapter.out.security.InMemoryLoginAttemptTracker;
import com.finanzas.identity.application.port.in.AuthSession;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.SessionStatus;
import com.finanzas.identity.domain.User;
import com.finanzas.identity.support.FakePasswordHasher;
import com.finanzas.identity.support.FakeTokenIssuer;
import com.finanzas.identity.support.InMemoryPasswordResetTokenRepository;
import com.finanzas.identity.support.InMemoryRefreshTokenRepository;
import com.finanzas.identity.support.InMemoryUserRepository;
import com.finanzas.identity.support.PassThroughTransactionRunner;
import com.finanzas.identity.support.SequentialOpaqueTokens;
import com.finanzas.identity.support.TestClock;
import com.finanzas.identity.support.TestProperties;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Un access token deja de servir en cuanto se anula su sesión, sin esperar a que venza. */
class ValidateSessionServiceTest {

    private final TestClock clock = new TestClock();
    private final SequentialOpaqueTokens opaque = new SequentialOpaqueTokens();
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryRefreshTokenRepository refreshTokens = new InMemoryRefreshTokenRepository();
    private final SessionIssuer sessions = new SessionIssuer(new FakeTokenIssuer(), opaque, refreshTokens, TestProperties.defaults(), clock);
    private final ValidateSessionService validate = new ValidateSessionService(refreshTokens);
    private final RefreshSessionService refresh = new RefreshSessionService(refreshTokens, users, opaque, sessions, new PassThroughTransactionRunner(), TestProperties.defaults(), clock);
    private final LogoutService logout = new LogoutService(refreshTokens, opaque, clock);
    private final ChangePasswordService change = new ChangePasswordService(new InMemoryPasswordResetTokenRepository(), users, refreshTokens, new FakePasswordHasher(),
            new PassThroughTransactionRunner(), clock, new InMemoryLoginAttemptTracker(TestProperties.defaults(), clock));
    private User user;

    private AuthSession open() {
        if (user == null) {
            user = User.register(new EmailAddress("ana@correo.com"), FakePasswordHasher.hashOf("MiClave2026"), "Ana");
            users.save(user).block();
        }
        return sessions.open(user).block();
    }

    private boolean active(AuthSession session) {
        return SessionStatus.OPEN.equals(validate.status(FakeTokenIssuer.sessionOf(session.accessToken())).block());
    }

    @Test
    void una_sesion_recien_abierta_esta_activa() {
        assertThat(active(open())).isTrue();
    }

    @Test
    void al_renovar_el_access_token_anterior_deja_de_servir_y_el_nuevo_si() {
        AuthSession first = open();
        AuthSession second = refresh.refresh(first.refreshToken()).block();
        assertThat(active(first)).isFalse();
        assertThat(active(second)).isTrue();
    }

    @Test
    void al_cerrar_sesion_el_access_token_deja_de_servir() {
        AuthSession session = open();
        logout.logout(user.id(), session.refreshToken()).block();
        assertThat(active(session)).isFalse();
    }

    @Test
    void cerrar_una_sesion_no_afecta_a_la_de_otro_dispositivo() {
        AuthSession phone = open();
        AuthSession laptop = open();
        logout.logout(user.id(), phone.refreshToken()).block();
        assertThat(active(phone)).isFalse();
        assertThat(active(laptop)).isTrue();
    }

    @Test
    void al_cambiar_la_contrasena_mueren_todas_las_sesiones() {
        AuthSession phone = open();
        AuthSession laptop = open();
        change.change(user.id(), "MiClave2026", "NuevaClave2026").block();
        assertThat(active(phone)).isFalse();
        assertThat(active(laptop)).isFalse();
    }

    @Test
    void reutilizar_un_refresh_token_viejo_mata_las_sesiones_y_sus_access_tokens() {
        AuthSession first = open();
        AuthSession second = refresh.refresh(first.refreshToken()).block();
        clock.advance(TestProperties.defaults().refreshGrace());
        try {
            refresh.refresh(first.refreshToken()).block();
        } catch (RuntimeException expected) {
            // 401 esperado: el token ya se había usado
        }
        assertThat(active(second)).isFalse();
    }

    @Test
    void una_sesion_desconocida_no_es_valida() {
        assertThat(SessionStatus.OPEN.equals(validate.status(UUID.randomUUID()).block())).isFalse();
    }
}
