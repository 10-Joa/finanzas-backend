package com.finanzas.identity.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.domain.ActiveSession;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.RefreshToken;
import com.finanzas.identity.domain.User;
import com.finanzas.identity.support.Expect;
import com.finanzas.identity.support.FakeTokenIssuer;
import com.finanzas.identity.support.InMemoryEmailVerificationTokenRepository;
import com.finanzas.identity.support.InMemoryPasswordResetTokenRepository;
import com.finanzas.identity.support.InMemoryRefreshTokenRepository;
import com.finanzas.identity.support.InMemoryUserRepository;
import com.finanzas.identity.support.PassThroughTransactionRunner;
import com.finanzas.identity.support.SequentialOpaqueTokens;
import com.finanzas.identity.support.TestClock;
import com.finanzas.identity.support.TestProperties;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UnauthorizedException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SessionsServiceTest {

    private final TestClock clock = new TestClock();
    private final SequentialOpaqueTokens opaque = new SequentialOpaqueTokens();
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryRefreshTokenRepository tokens = new InMemoryRefreshTokenRepository();
    private final InMemoryPasswordResetTokenRepository resets = new InMemoryPasswordResetTokenRepository();
    private final SessionIssuer issuer = new SessionIssuer(new FakeTokenIssuer(), opaque, tokens, TestProperties.defaults(), clock);
    private final RefreshSessionService refresh = new RefreshSessionService(tokens, users, opaque, issuer, new PassThroughTransactionRunner(), TestProperties.defaults(), clock);
    private final SessionsService service = new SessionsService(tokens, resets, new InMemoryEmailVerificationTokenRepository(), users,
            new PassThroughTransactionRunner(), clock);
    private final User ana = user("ana@correo.com");
    private final User luis = user("luis@correo.com");

    private User user(String email) {
        User user = User.register(new EmailAddress(email), "h", "Alguien");
        users.save(user).block();
        return user;
    }

    private RefreshToken open(User user) {
        return tokens.get(opaque.hash(issuer.open(user).block().refreshToken()));
    }

    private List<UUID> active(User user) {
        return service.list(user.id()).map(ActiveSession::id).collectList().block();
    }

    @Test
    void lista_y_cierra_solo_las_propias() {
        RefreshToken one = open(ana);
        RefreshToken two = open(ana);
        RefreshToken other = open(luis);
        assertThat(active(ana)).containsExactly(two.id(), one.id());
        Expect.thrown(NotFoundException.class, () -> service.close(ana.id(), other.id()).block());
        service.close(ana.id(), one.id()).block();
        Expect.thrown(NotFoundException.class, () -> service.close(ana.id(), one.id()).block());
        assertThat(active(ana)).containsExactly(two.id());
        open(ana);
        service.closeOthers(ana.id(), two.id()).block();
        assertThat(active(ana)).containsExactly(two.id());
        assertThat(active(luis)).containsExactly(other.id());
    }

    @Test
    void a_la_sexta_sesion_se_cierra_la_mas_antigua() {
        RefreshToken first = open(ana);
        RefreshToken second = open(ana);
        for (int i = 0; i < 4; i++) {
            open(ana);
        }
        assertThat(active(ana)).hasSize(5).doesNotContain(first.id()).contains(second.id());
    }

    /** El dispositivo cerrado intentará renovar solo: no es un robo y no debe cerrar las demás. */
    @Test
    void renovar_una_sesion_cerrada_falla_sin_cerrar_las_otras() {
        String closed = issuer.open(ana).block().refreshToken();
        RefreshToken other = open(ana);
        service.closeOthers(ana.id(), other.id()).block();
        Expect.thrown(UnauthorizedException.class, () -> refresh.refresh(closed).block());
        assertThat(active(ana)).containsExactly(other.id());
    }

    @Test
    void al_renovar_se_conserva_el_inicio_y_no_cuenta_como_otra_sesion() {
        String token = issuer.open(ana).block().refreshToken();
        Instant started = clock.instant();
        for (int i = 0; i < 7; i++) {
            clock.advance(Duration.ofHours(1));
            token = refresh.refresh(token).block().refreshToken();
        }
        assertThat(active(ana)).hasSize(1);
        assertThat(tokens.get(opaque.hash(token)).sessionStartedAt()).isEqualTo(started);
    }

    @Test
    void borra_lo_que_vencio_hace_mas_de_un_dia() {
        open(ana);
        clock.advance(TestProperties.defaults().refreshTokenTtl().plus(Duration.ofHours(1)));
        assertThat(service.cleanUp().block()).isZero();   // quien presente uno robado todavía cierra las sesiones
        clock.advance(Duration.ofDays(1));
        assertThat(service.cleanUp().block()).isEqualTo(1L);
        assertThat(tokens.count()).isZero();
    }
}
