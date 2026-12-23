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
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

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

    /** Las dos leyeron el token cuando aún valía; la otra ya lo anuló. */
    @Test
    void de_dos_renovaciones_a_la_vez_solo_una_lo_consigue() {
        AuthSession first = openSession();
        RefreshToken read = refreshTokens.get(opaque.hash(first.refreshToken()));
        service.refresh(first.refreshToken()).block();
        InMemoryRefreshTokenRepository late = new InMemoryRefreshTokenRepository() {
            @Override
            public Mono<RefreshToken> findByHash(String hash) {
                return Mono.just(read);
            }

            @Override
            public Mono<Boolean> revoke(UUID id, UUID replacedBy, Instant at) {
                return refreshTokens.revoke(id, replacedBy, at);
            }
        };
        RefreshSessionService second = new RefreshSessionService(late, users, opaque,
                new SessionIssuer(new FakeTokenIssuer(), opaque, late, TestProperties.defaults(), clock), new PassThroughTransactionRunner(), clock);
        assertThat(Expect.thrown(UnauthorizedException.class, () -> second.refresh(first.refreshToken()).block()).code())
                .isEqualTo("AUTH_REFRESH_INVALID");
        assertThat(late.count()).isZero();
        assertThat(refreshTokens.activeCount(first.user().id())).isEqualTo(1L);
    }

    /** El cambio de contraseña ganó el turno: cierra todas las sesiones justo antes de que la renovación reserve a la persona. */
    @Test
    void una_renovacion_que_espero_a_un_cambio_de_contrasena_no_abre_sesion() {
        AuthSession first = openSession();
        InMemoryUserRepository waiting = new InMemoryUserRepository() {
            @Override
            public Mono<User> findByIdForUpdate(UserId id) {
                return refreshTokens.revokeAllForUser(id, clock.instant()).then(super.findByIdForUpdate(id));
            }
        };
        waiting.save(users.all().getFirst()).block();
        RefreshSessionService late = new RefreshSessionService(refreshTokens, waiting, opaque, sessions, new PassThroughTransactionRunner(), clock);
        Expect.thrown(UnauthorizedException.class, () -> late.refresh(first.refreshToken()).block());
        assertThat(refreshTokens.activeCount(first.user().id())).isZero();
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
