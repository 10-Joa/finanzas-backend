package com.finanzas.identity.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.domain.EmailVerificationToken;
import com.finanzas.identity.domain.PasswordResetToken;
import com.finanzas.identity.domain.SessionStatus;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.domain.Language;
import java.time.temporal.ChronoUnit;
import org.springframework.dao.DuplicateKeyException;
import com.finanzas.identity.domain.ActiveSession;
import com.finanzas.identity.domain.AccentColor;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.Invitation;
import com.finanzas.identity.domain.RefreshToken;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.PostgresDatabase;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.connection.R2dbcTransactionManager;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.transaction.reactive.TransactionalOperator;
import org.testcontainers.junit.jupiter.Testcontainers;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Testcontainers(disabledWithoutDocker = true)
class R2dbcSessionsAndInvitationsTest {

    private static final DatabaseClient DB = PostgresDatabase.client();

    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final WorkspaceId other = new WorkspaceId(UUID.randomUUID());
    private final UserId user = new UserId(UUID.randomUUID());

    private static void sql(String statement) {
        DB.sql(statement).fetch().rowsUpdated().block();
    }

    @BeforeEach
    void seed() {
        for (WorkspaceId w : List.of(ws, other)) {
            sql("INSERT INTO workspaces (id, name, base_currency, timezone) VALUES ('" + w.value() + "', 'Hogar', 'PEN', 'America/Lima')");
        }
        sql("INSERT INTO users (id, email, password_hash, name) VALUES ('" + user.value() + "', '" + user.value() + "@correo.com', 'h', 'Ana')");
    }

    private final R2dbcRefreshTokenRepository tokens = new R2dbcRefreshTokenRepository(DB);
    private final R2dbcInvitationRepository invitations = new R2dbcInvitationRepository(DB);
    private final Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    private RefreshToken open(Instant expires, String device) {
        UUID id = UUID.randomUUID();
        RefreshToken token = new RefreshToken(id, user, id.toString(), expires, null, null, now.minusSeconds(60), device);
        tokens.save(token).block();
        return token;
    }

    private RefreshToken open() {
        return open(now.plus(Duration.ofDays(30)), "Firefox");
    }

    private List<UUID> active() {
        return tokens.findActive(user).map(ActiveSession::id).collectList().block();
    }

    @Test
    void un_enlace_de_recuperacion_se_gasta_una_sola_vez_aunque_lleguen_varios_a_la_vez() {
        R2dbcPasswordResetTokenRepository links = new R2dbcPasswordResetTokenRepository(DB);
        PasswordResetToken link = new PasswordResetToken(UUID.randomUUID(), user, UUID.randomUUID().toString(), now.plusSeconds(900), null);
        PasswordResetToken pending = new PasswordResetToken(UUID.randomUUID(), user, UUID.randomUUID().toString(), now.plusSeconds(900), null);
        PasswordResetToken expired = new PasswordResetToken(UUID.randomUUID(), user, UUID.randomUUID().toString(), now.minusSeconds(1), null);
        Flux.just(link, pending, expired).concatMap(links::save).blockLast();

        List<Boolean> results = Flux.range(0, 8).flatMap(i -> links.consume(link.id(), now)).collectList().block();
        assertThat(results).containsOnlyOnce(true).hasSize(8);
        assertThat(links.consume(expired.id(), now).block()).isFalse();
        links.revokeAllForUser(user, now).block();
        assertThat(links.consume(pending.id(), now).block()).isFalse();
    }

    /** Una sesión que se abre o se renueva mientras cambia la contraseña: el cambio espera y también la cierra. */
    @Test
    void cambiar_la_contrasena_cierra_tambien_la_sesion_que_se_estaba_abriendo() {
        R2dbcUserRepository users = new R2dbcUserRepository(DB);
        TransactionalOperator tx = TransactionalOperator.create(new R2dbcTransactionManager(DB.getConnectionFactory()));
        RefreshToken old = open();
        UUID fresh = UUID.randomUUID();
        CountDownLatch reserved = new CountDownLatch(1);
        Mono<Boolean> rotate = tx.transactional(users.findByIdForUpdate(user).then(Mono.defer(() -> tokens.revoke(old.id(), fresh, now)))
                .doOnNext(revoked -> reserved.countDown()).delayElement(Duration.ofMillis(400))
                .flatMap(revoked -> tokens.save(new RefreshToken(fresh, user, fresh.toString(), now.plusSeconds(900), null, null, now, null))))
                .thenReturn(true);
        Mono<Boolean> change = Mono.fromCallable(() -> reserved.await(10, TimeUnit.SECONDS)).subscribeOn(Schedulers.boundedElastic())
                .then(Mono.defer(() -> tx.transactional(users.updatePasswordHash(user, "nuevo")
                        .then(Mono.defer(() -> tokens.revokeAllForUser(user, now)))))).thenReturn(true);
        Mono.zip(rotate, change).block(Duration.ofSeconds(20));
        assertThat(tokens.findByHash(fresh.toString()).block()).isNotNull();
        assertThat(active()).isEmpty();
    }

    @Test
    void cambia_el_nombre_de_una_sola_persona() {
        R2dbcUserRepository users = new R2dbcUserRepository(DB);
        User eva = users.save(User.register(new EmailAddress(UUID.randomUUID() + "@correo.com"), "h", "Eva")).block();
        User leo = users.save(User.register(new EmailAddress(UUID.randomUUID() + "@correo.com"), "h", "Leo")).block();
        users.updateName(eva.id(), "Eva Ruiz").block();
        assertThat(users.findById(eva.id()).block()).isEqualTo(eva.renamed("Eva Ruiz"));
        assertThat(users.findById(leo.id()).block()).isEqualTo(leo);
    }

    @Test
    void guarda_cualquiera_de_los_colores_y_solo_a_esa_persona() {
        R2dbcUserRepository users = new R2dbcUserRepository(DB);
        User eva = users.save(User.register(new EmailAddress(UUID.randomUUID() + "@correo.com"), "h", "Eva")).block();
        User leo = users.save(User.register(new EmailAddress(UUID.randomUUID() + "@correo.com"), "h", "Leo")).block();
        for (AccentColor color : AccentColor.values()) {
            users.updateAccentColor(eva.id(), color).block();
            assertThat(users.findById(eva.id()).block()).isEqualTo(eva.withAccentColor(color));
        }
        assertThat(users.findById(leo.id()).block()).isEqualTo(leo);
    }

    @Test
    void confirma_el_correo_una_sola_vez_y_conserva_la_fecha() {
        R2dbcEmailVerificationTokenRepository links = new R2dbcEmailVerificationTokenRepository(DB);
        R2dbcUserRepository users = new R2dbcUserRepository(DB);
        User eva = users.save(User.register(new EmailAddress(UUID.randomUUID() + "@correo.com"), "h", "Eva")).block();
        assertThat(users.findById(eva.id()).block()).isEqualTo(eva);
        links.save(new EmailVerificationToken(UUID.randomUUID(), eva.id(), "h-" + eva.id().value(), now.plusSeconds(60))).block();
        links.save(new EmailVerificationToken(UUID.randomUUID(), eva.id(), "v-" + eva.id().value(), now.minusSeconds(60))).block();

        assertThat(links.consume(user, "h-" + eva.id().value(), now).block()).isFalse();
        assertThat(links.consume(eva.id(), "v-" + eva.id().value(), now).block()).isFalse();
        assertThat(Flux.range(0, 6).flatMap(i -> links.consume(eva.id(), "h-" + eva.id().value(), now)).collectList().block()).containsOnlyOnce(true);
        assertThat(links.deleteExpired(now).block()).isEqualTo(1);

        users.markEmailVerified(eva.id(), now).block();
        users.markEmailVerified(eva.id(), now.plusSeconds(5)).block();
        assertThat(users.findById(eva.id()).block().emailVerifiedAt()).isEqualTo(now);
        User born = users.save(User.register(new EmailAddress(UUID.randomUUID() + "@correo.com"), "h", "Leo").withEmailVerified(now)).block();
        assertThat(users.findById(born.id()).block()).isEqualTo(born);
    }

    @Test
    void cambia_el_reemplazo_de_un_token_renovado_sin_tocar_cuando_se_anulo() {
        RefreshToken rotated = open();
        RefreshToken current = open();
        UUID lost = UUID.randomUUID();
        UUID fresh = UUID.randomUUID();
        tokens.revoke(rotated.id(), lost, now).block();
        tokens.replaceSuccessor(rotated.id(), fresh).block();
        tokens.replaceSuccessor(current.id(), fresh).block();

        RefreshToken read = tokens.findByHash(rotated.tokenHash()).block();
        assertThat(read.replacedBy()).isEqualTo(fresh);
        assertThat(read.revokedAt()).isEqualTo(now);
        assertThat(tokens.findByHash(current.tokenHash()).block().replacedBy()).isNull();
    }

    @Test
    void una_cuenta_deshabilitada_pierde_sus_sesiones() {
        RefreshToken token = open();
        assertThat(tokens.status(token.id()).block()).isEqualTo(SessionStatus.OPEN);
        sql("UPDATE users SET disabled_at = now() WHERE id = '" + user.value() + "'");
        assertThat(tokens.status(token.id()).block()).isEqualTo(SessionStatus.CLOSED);
    }

    @Test
    void guarda_el_inicio_y_el_dispositivo_y_solo_se_anula_una_vez() {
        RefreshToken token = open();
        assertThat(tokens.findByHash(token.tokenHash()).block()).isEqualTo(token);
        assertThat(tokens.findActive(user).blockFirst()).extracting(ActiveSession::device, ActiveSession::startedAt)
                .containsExactly("Firefox", token.sessionStartedAt());
        assertThat(tokens.revoke(token.id(), null, now).block()).isTrue();
        assertThat(tokens.revoke(token.id(), null, now).block()).isFalse();
        assertThat(active()).isEmpty();
    }

    @Test
    void cierra_la_pedida_las_otras_o_las_que_sobran() {
        RefreshToken a = open();
        RefreshToken b = open();
        RefreshToken c = open(now.plus(Duration.ofDays(1)), null);
        assertThat(active()).containsExactly(c.id(), b.id(), a.id());
        assertThat(tokens.close(new UserId(UUID.randomUUID()), a.id(), now).block()).isFalse();
        tokens.closeOldest(user, 2, now).block();
        assertThat(active()).containsExactly(c.id(), b.id());
        assertThat(tokens.close(user, c.id(), now).block()).isTrue();
        assertThat(tokens.close(user, c.id(), now).block()).isFalse();
        RefreshToken d = open();
        tokens.closeOthers(user, d.id(), now).block();
        assertThat(active()).containsExactly(d.id());
    }

    @Test
    void borra_las_vencidas_aunque_otra_las_cite() {
        RefreshToken old = open(now.minus(Duration.ofDays(3)), null);
        RefreshToken live = open();
        tokens.revoke(old.id(), live.id(), now).block();
        assertThat(tokens.deleteExpired(now.minus(Duration.ofDays(1))).block()).isGreaterThanOrEqualTo(1L);
        assertThat(tokens.findByHash(old.tokenHash()).block()).isNull();
        assertThat(active()).containsExactly(live.id());
    }

    @Test
    void solo_cabe_una_invitacion_abierta_por_correo_y_las_vencidas_se_cierran() {
        EmailAddress email = new EmailAddress("beto@correo.com");
        invitations.save(Invitation.issue(ws, email, Role.EDITOR, UUID.randomUUID().toString(), user, now.minus(Duration.ofDays(8)))).block();
        Invitation fresh = Invitation.issue(ws, email, Role.EDITOR, UUID.randomUUID().toString(), user, now);
        Expect.thrown(DuplicateKeyException.class, () -> invitations.save(fresh).block());
        invitations.revokeExpired(ws, email, now).block();
        invitations.save(fresh).block();
        invitations.revokeExpired(ws, email, now).block();
        assertThat(invitations.listPending(ws, now).map(Invitation::id).collectList().block()).containsExactly(fresh.id());
    }

    @Test
    void guarda_el_idioma_solo_a_esa_persona() {
        R2dbcUserRepository users = new R2dbcUserRepository(DB);
        User eva = users.save(User.register(new EmailAddress(UUID.randomUUID() + "@correo.com"), "h", "Eva")).block();
        User leo = users.save(User.register(new EmailAddress(UUID.randomUUID() + "@correo.com"), "h", "Leo").withLanguage(Language.ENGLISH)).block();
        users.updateLanguage(eva.id(), Language.ENGLISH).block();
        assertThat(users.findById(eva.id()).block()).isEqualTo(eva.withLanguage(Language.ENGLISH));
        users.updateLanguage(eva.id(), Language.SPANISH).block();
        assertThat(users.findById(eva.id()).block()).isEqualTo(eva);
        assertThat(users.findById(leo.id()).block().locale()).isEqualTo("en-US");
    }
}
