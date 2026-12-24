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
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class RefreshSessionServiceTest {

    private static final Duration GRACE = TestProperties.defaults().refreshGrace();

    private final TestClock clock = new TestClock();
    private final SequentialOpaqueTokens opaque = new SequentialOpaqueTokens();
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryRefreshTokenRepository refreshTokens = new InMemoryRefreshTokenRepository();
    private final SessionIssuer sessions = new SessionIssuer(new FakeTokenIssuer(), opaque, refreshTokens, TestProperties.defaults(), clock);
    private final RefreshSessionService service = new RefreshSessionService(refreshTokens, users, opaque, sessions,
            new PassThroughTransactionRunner(), TestProperties.defaults(), clock);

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
        clock.advance(GRACE);

        expectInvalid(first.refreshToken());          // el token viejo vuelve a aparecer: se asume robo
        expectInvalid(second.refreshToken());         // y el nuevo también queda anulado
        assertThat(refreshTokens.activeCount(first.user().id())).isEqualTo(0L);
    }

    @Test
    void si_la_respuesta_se_perdio_se_puede_repetir_dentro_del_margen() {
        AuthSession first = openSession();
        Instant started = refreshTokens.get(opaque.hash(first.refreshToken())).sessionStartedAt();
        AuthSession lost = service.refresh(first.refreshToken()).block();
        clock.advance(GRACE.minusSeconds(1));
        AuthSession received = service.refresh(first.refreshToken()).block();

        assertThat(refreshTokens.get(opaque.hash(lost.refreshToken())).isRevoked()).isTrue();
        assertThat(refreshTokens.get(opaque.hash(received.refreshToken())).sessionStartedAt()).isEqualTo(started);
        assertThat(refreshTokens.activeCount(first.user().id())).isEqualTo(1L);
        assertThat(service.refresh(received.refreshToken()).block()).isNotNull();
    }

    @Test
    void se_puede_perder_la_respuesta_dos_veces_pero_el_margen_no_se_alarga() {
        AuthSession first = openSession();
        service.refresh(first.refreshToken()).block();
        clock.advance(Duration.ofSeconds(25));
        service.refresh(first.refreshToken()).block();
        clock.advance(Duration.ofSeconds(25));
        assertThat(service.refresh(first.refreshToken()).block()).isNotNull();

        clock.advance(Duration.ofSeconds(25));        // 75 s desde la primera renovación
        expectInvalid(first.refreshToken());
        assertThat(refreshTokens.activeCount(first.user().id())).isZero();
    }

    /** Quien recibió el token nuevo ya siguió adelante: el viejo solo puede ser una copia, aunque haya pasado un segundo. */
    @Test
    void dentro_del_margen_un_token_cuyo_reemplazo_ya_se_uso_cierra_todas_las_sesiones() {
        AuthSession first = openSession();
        AuthSession second = service.refresh(first.refreshToken()).block();
        AuthSession third = service.refresh(second.refreshToken()).block();

        expectInvalid(first.refreshToken());
        assertThat(refreshTokens.get(opaque.hash(third.refreshToken())).isRevoked()).isTrue();
        assertThat(refreshTokens.activeCount(first.user().id())).isZero();
    }

    /** Si quien repitió fue un intruso, la persona usa después el token que sí recibió y se cierra todo. */
    @Test
    void una_copia_usada_dentro_del_margen_se_descubre_despues() {
        AuthSession first = openSession();
        AuthSession owner = service.refresh(first.refreshToken()).block();
        AuthSession thief = service.refresh(first.refreshToken()).block();
        clock.advance(Duration.ofMinutes(15));

        expectInvalid(owner.refreshToken());
        expectInvalid(thief.refreshToken());
        assertThat(refreshTokens.activeCount(first.user().id())).isZero();
    }

    @Test
    void el_margen_no_revive_una_sesion_cerrada_ni_una_cuenta_deshabilitada() {
        AuthSession closed = openSession();
        refreshTokens.revoke(refreshTokens.get(opaque.hash(closed.refreshToken())).id(), null, clock.instant()).block();
        expectInvalid(closed.refreshToken());

        AuthSession first = sessions.open(users.all().getFirst()).block();
        service.refresh(first.refreshToken()).block();
        refreshTokens.revokeAllForUser(first.user().id(), clock.instant()).block();   // cambió la contraseña
        expectInvalid(first.refreshToken());
        assertThat(refreshTokens.activeCount(first.user().id())).isZero();
    }

    /** Las dos leyeron el token cuando aún valía. Al llegarle el turno, la segunda ve que ya se renovó y no deja dos sesiones. */
    @Test
    void de_dos_renovaciones_a_la_vez_queda_una_sola_sesion() {
        AuthSession first = openSession();
        RefreshToken read = refreshTokens.get(opaque.hash(first.refreshToken()));
        InMemoryUserRepository waiting = new InMemoryUserRepository() {
            @Override
            public Mono<User> findByIdForUpdate(UserId id) {
                return refreshTokens.get(read.tokenHash()).isRevoked() ? super.findByIdForUpdate(id)
                        : service.refresh(first.refreshToken()).then(super.findByIdForUpdate(id));
            }
        };
        waiting.save(users.all().getFirst()).block();
        RefreshSessionService second = new RefreshSessionService(refreshTokens, waiting, opaque, sessions, new PassThroughTransactionRunner(),
                TestProperties.defaults(), clock);

        AuthSession last = second.refresh(first.refreshToken()).block();
        assertThat(refreshTokens.count()).isEqualTo(3);
        assertThat(refreshTokens.get(opaque.hash(last.refreshToken())).isRevoked()).isFalse();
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
        RefreshSessionService late = new RefreshSessionService(refreshTokens, waiting, opaque, sessions, new PassThroughTransactionRunner(), TestProperties.defaults(), clock);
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
