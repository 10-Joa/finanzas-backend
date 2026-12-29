package com.finanzas.identity.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.application.port.in.InviteMemberUseCase.InviteMemberCommand;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.User;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.identity.support.Expect;
import com.finanzas.identity.support.InMemoryEmailVerificationTokenRepository;
import com.finanzas.identity.support.TestProperties;
import com.finanzas.shared.application.UsageStore;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.TooManyRequestsException;
import com.finanzas.shared.domain.ValidationException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class VerifyEmailServiceTest {

    private final Scenario s = new Scenario();
    private final InMemoryEmailVerificationTokenRepository links = new InMemoryEmailVerificationTokenRepository();
    private final EmailVerificationSender sender = new EmailVerificationSender(links, s.tokens, s.emails, TestProperties.defaults(), s.clock,
            new EmailQuota(TestProperties.defaults(), s.clock, UsageStore.NONE));
    private final VerifyEmailService service = new VerifyEmailService(s.users, links, s.tokens, sender, s.tx, s.clock, UsageStore.NONE);
    private final User eva = unverified("eva@correo.com");

    private User unverified(String email) {
        return s.users.save(User.register(new EmailAddress(email), "h", "Eva")).block();
    }

    private boolean verified(User user) {
        return s.users.findById(user.id()).block().isEmailVerified();
    }

    /** Pide un enlace y devuelve su token. */
    private String link(User user) {
        assertThat(service.resend(user.id()).block()).isTrue();
        String text = s.emails.sent().getLast().text();
        int start = text.indexOf("#token=") + "#token=".length();
        return text.substring(start, text.indexOf('\n', start));
    }

    private void rejected(User user, String token) {
        assertThat(Expect.thrown(NotFoundException.class, () -> service.verify(user.id(), token).block()).code()).isEqualTo("TOKEN_INVALID_OR_EXPIRED");
    }

    @Test
    void el_enlace_confirma_su_cuenta_y_repetirlo_no_molesta() {
        String token = link(eva);
        service.verify(eva.id(), " " + token + " ").block();
        assertThat(verified(eva)).isTrue();
        service.verify(eva.id(), token).block();
        assertThat(service.resend(eva.id()).block()).isFalse();
        assertThat(s.emails.sent()).hasSize(1);
    }

    @Test
    void el_enlace_de_otra_cuenta_no_sirve_ni_se_gasta() {
        User intruder = unverified("intruso@correo.com");
        String token = link(eva);
        rejected(intruder, token);
        assertThat(verified(intruder)).isFalse();
        service.verify(eva.id(), token).block();
        assertThat(verified(eva)).isTrue();
    }

    @Test
    void vence_a_las_24_horas_y_un_token_inventado_no_sirve() {
        String token = link(eva);
        rejected(eva, "inventado");
        Expect.thrown(ValidationException.class, () -> service.verify(eva.id(), " ").block());
        s.clock.advance(Duration.ofHours(24));
        rejected(eva, token);
        assertThat(verified(eva)).isFalse();
    }

    @Test
    void no_se_pueden_pedir_correos_sin_limite() {
        for (int i = 0; i < 5; i++) {
            link(eva);
        }
        Expect.thrown(TooManyRequestsException.class, () -> service.resend(eva.id()).block());
        assertThat(s.emails.sent()).hasSize(5);
        s.clock.advance(Duration.ofDays(1));
        link(eva);
    }

    @Test
    void si_el_correo_no_sale_lo_dice() {
        EmailVerificationSender broken = new EmailVerificationSender(links, s.tokens, m -> Mono.error(new IllegalStateException("x")), TestProperties.defaults(), s.clock,
                new EmailQuota(TestProperties.defaults(), s.clock, UsageStore.NONE));
        assertThat(new VerifyEmailService(s.users, links, s.tokens, broken, s.tx, s.clock, UsageStore.NONE).resend(eva.id()).block()).isFalse();
    }

    @Test
    void sin_confirmar_no_invita_ni_ve_ni_acepta_invitaciones() {
        Workspace own = s.ownedWorkspace(eva, "Lo mío");
        User ana = s.user("Ana", "ana@correo.com");
        Workspace home = s.ownedWorkspace(ana, "Hogar");
        String token = Scenario.tokenOf(s.invite.invite(ana.id(), home.id(), new InviteMemberCommand("eva@correo.com", "EDITOR")).block().link());

        for (Mono<?> action : new Mono<?>[] {s.invite.invite(eva.id(), own.id(), new InviteMemberCommand("x@correo.com", "VIEWER")),
                s.myInvitations.list(eva.id()).collectList(), s.accept.accept(eva.id(), token)}) {
            assertThat(Expect.thrown(ForbiddenException.class, action::block).code()).isEqualTo("EMAIL_NOT_VERIFIED");
        }
        assertThat(s.memberships.find(eva.id(), home.id()).block()).isNull();

        service.verify(eva.id(), link(eva)).block();
        assertThat(s.myInvitations.list(eva.id()).collectList().block()).hasSize(1);
        assertThat(s.accept.accept(eva.id(), token).block().role()).isEqualTo(Role.EDITOR);
    }
}
