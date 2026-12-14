package com.finanzas.identity.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.application.port.in.AuthSession;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.RefreshToken;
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
import com.finanzas.shared.domain.UnauthorizedException;
import com.finanzas.shared.domain.ValidationException;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class RefreshSessionServiceTest {

    private final TestClock clock = new TestClock();
    private final SequentialOpaqueTokens opaque = new SequentialOpaqueTokens();
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryRefreshTokenRepository refreshTokens = new InMemoryRefreshTokenRepository();
    private final SessionIssuer sessions = new SessionIssuer(new FakeTokenIssuer(), opaque, refreshTokens, TestProperties.defaults(), clock);
    private final RefreshSessionService service = new RefreshSessionService(refreshTokens, users, opaque, sessions,
            new PassThroughTransactionRunner(), clock);

    private AuthSession openSession() {
        User user = User.register(new EmailAddress("ana@correo.com"), FakePasswordHasher.hashOf("MiClave2026"), "Ana");
        users.save(user).block();
        return sessions.open(user).block();
    }

    private void expectInvalid(String token) {
        UnauthorizedException e = Expect.thrown(UnauthorizedException.class, () -> service.refresh(token).block());
        assertThat(e.code()).isEqualTo("AUTH_REFRESH_INVALID");
    }

    @Test
    void rota_el_token_el_anterior_queda_anulado_y_apunta_al_nuevo() {
        AuthSession first = openSession();
        AuthSession second = service.refresh(first.refreshToken()).block();

        assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
        RefreshToken old = refreshTokens.get(opaque.hash(first.refreshToken()));
        RefreshToken fresh = refreshTokens.get(opaque.hash(second.refreshToken()));
        assertThat(old.isRevoked()).isTrue();
        assertThat(old.replacedBy()).isEqualTo(fresh.id());
        assertThat(fresh.isRevoked()).isFalse();
        // el nuevo sirve para seguir renovando
        assertThat(service.refresh(second.refreshToken()).block().refreshToken()).isNotNull();
    }

    @Test
    void reutilizar_un_token_ya_usado_cierra_todas_las_sesiones() {
        AuthSession first = openSession();
        AuthSession second = service.refresh(first.refreshToken()).block();

        expectInvalid(first.refreshToken());          // el token viejo vuelve a aparecer: se asume robo
        expectInvalid(second.refreshToken());         // y el nuevo también queda anulado
        assertThat(refreshTokens.activeCount(first.user().id())).isEqualTo(0L);
    }

    @Test
    void un_token_vencido_no_sirve() {
        AuthSession first = openSession();
        clock.advance(Duration.ofDays(31));
        expectInvalid(first.refreshToken());
    }

    @Test
    void un_token_desconocido_no_sirve_y_uno_vacio_es_invalido() {
        openSession();
        expectInvalid("token-inventado");
        Expect.thrown(ValidationException.class, () -> service.refresh("  ").block());
    }
}
