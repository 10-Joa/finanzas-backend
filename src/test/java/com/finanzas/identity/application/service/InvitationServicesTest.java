package com.finanzas.identity.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.application.port.in.InvitationPreviewView;
import com.finanzas.identity.application.port.in.InvitationView;
import com.finanzas.identity.application.port.in.InviteMemberUseCase.InviteMemberCommand;
import com.finanzas.identity.application.port.in.WorkspaceView;
import com.finanzas.identity.application.port.out.SendEmailPort.EmailMessage;
import com.finanzas.identity.domain.Invitation;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.User;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.Language;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class InvitationServicesTest {

    private final Scenario s = new Scenario();
    private final User ana = s.user("Ana Torres", "ana@correo.com");
    private final User beto = s.user("Beto Ruiz", "beto@correo.com");
    private final Workspace ws = s.ownedWorkspace(ana, "Hogar");

    private InvitationView invite(String email, String role) {
        return s.invite.invite(ana.id(), ws.id(), new InviteMemberCommand(email, role)).block();
    }

    private static String token(InvitationView view) {
        return Scenario.tokenOf(view.link());
    }

    // ---- invitar ----

    @Test
    void invita_guardando_solo_el_hash_y_devuelve_el_enlace_con_el_token() {
        InvitationView view = invite("  Nueva@Correo.com ", "viewer");

        Invitation i = view.invitation();
        assertThat(i.email().value()).isEqualTo("nueva@correo.com");
        assertThat(i.role()).isEqualTo(Role.VIEWER);
        assertThat(i.workspaceId()).isEqualTo(ws.id());
        assertThat(i.invitedBy()).isEqualTo(ana.id());
        assertThat(i.expiresAt()).isEqualTo(s.clock.instant().plus(Duration.ofDays(7)));
        assertThat(view.link()).isEqualTo("http://localhost:4200/invitations#token=tok-1");
        assertThat(i.tokenHash()).isEqualTo("H(tok-1)");
        assertThat(s.invitations.all()).hasSize(1);
        assertThat(s.invitations.all().get(0).tokenHash()).isNotEqualTo("tok-1");
    }

    @Test
    void el_historial_no_guarda_el_correo_completo_ni_el_enlace() {
        InvitationView view = invite("beto@correo.com", "EDITOR");
        assertThat(s.changeEvents.published()).singleElement().extracting("entity", "action").containsExactly("invitation", "CREATE");
        assertThat(s.changeEvents.published().toString()).doesNotContain("beto@correo.com").doesNotContain(token(view));
    }

    @Test
    void envia_el_correo_con_el_enlace_quien_invita_y_el_espacio() {
        assertThat(invite("nueva@correo.com", "EDITOR").emailSent()).isTrue();

        assertThat(s.emails.sent()).hasSize(1);
        EmailMessage mail = s.emails.sent().get(0);
        assertThat(mail.to()).isEqualTo("nueva@correo.com");
        assertThat(mail.subject()).contains("Ana Torres").contains("Hogar");
        assertThat(mail.text()).contains("http://localhost:4200/invitations#token=tok-1").contains("Editor");
    }

    @Test
    void con_send_email_en_false_crea_la_invitacion_y_devuelve_el_enlace_sin_enviar_correo() {
        InvitationView view = s.invite.invite(ana.id(), ws.id(), new InviteMemberCommand("nueva@correo.com", "EDITOR", false)).block();

        assertThat(view.link()).isEqualTo("http://localhost:4200/invitations#token=tok-1");
        assertThat(s.invitations.all()).hasSize(1);
        assertThat(view.emailSent()).isFalse();
        assertThat(s.emails.sent()).isEmpty();
        assertThat(s.preview.preview(token(view)).block().workspaceName()).isEqualTo("Hogar");
    }

    @Test
    void si_el_correo_falla_la_invitacion_igual_se_crea_y_el_enlace_se_devuelve() {
        InvitationView view = s.invite(message -> Mono.error(new IllegalStateException("smtp caído")))
                .invite(ana.id(), ws.id(), new InviteMemberCommand("nueva@correo.com", "VIEWER")).block();

        assertThat(view.link()).contains("#token=");
        assertThat(view.emailSent()).isFalse();
        assertThat(s.invitations.all()).hasSize(1);
    }

    @Test
    void no_llena_el_buzon_de_nadie_pero_el_enlace_se_crea_igual() {
        for (int i = 0; i < 3; i++) {
            s.manageInvitations.revoke(ana.id(), ws.id(), invite("nueva@correo.com", "VIEWER").invitation().id()).block();
        }
        InvitationView fourth = invite("nueva@correo.com", "VIEWER");
        assertThat(fourth.emailSent()).isFalse();
        assertThat(fourth.link()).contains("#token=");
        assertThat(s.emails.sent()).hasSize(3);
        for (int i = 0; i < 20; i++) {
            invite("p" + i + "@correo.com", "VIEWER");
        }
        assertThat(s.emails.sent()).hasSize(19);   // 20 al día por persona, contando el omitido
    }

    @Test
    void con_un_rol_y_un_correo_validos_y_como_dueno_con_la_contrasena() {
        assertThat(Expect.thrown(ValidationException.class, () -> invite("nueva@correo.com", "OWNER")).field()).isEqualTo("password");
        assertThat(Expect.thrown(ValidationException.class, () -> invite("nueva@correo.com", "JEFE")).field()).isEqualTo("role");
        assertThat(Expect.thrown(ValidationException.class, () -> invite("nueva@correo.com", null)).field()).isEqualTo("role");
        assertThat(Expect.thrown(ValidationException.class, () -> invite("no-es-correo", "VIEWER")).field()).isEqualTo("email");
        assertThat(s.invitations.all()).isEmpty();
        assertThat(s.emails.sent()).isEmpty();
    }

    @Test
    void solo_el_duenio_invita() {
        s.join(ws, beto, Role.EDITOR);
        ForbiddenException e = Expect.thrown(ForbiddenException.class,
                () -> s.invite.invite(beto.id(), ws.id(), new InviteMemberCommand("nueva@correo.com", "VIEWER")).block());
        assertThat(e.code()).isEqualTo("ROLE_INSUFFICIENT");
        User intruso = s.user("Intruso", "intruso@correo.com");
        assertThat(Expect.thrown(ForbiddenException.class,
                () -> s.invite.invite(intruso.id(), ws.id(), new InviteMemberCommand("nueva@correo.com", "VIEWER")).block()).code())
                .isEqualTo("NOT_A_MEMBER");
        assertThat(s.invitations.all()).isEmpty();
    }

    @Test
    void no_invita_a_quien_ya_es_miembro_sin_distinguir_mayusculas() {
        s.join(ws, beto, Role.VIEWER);
        assertThat(Expect.thrown(ConflictException.class, () -> invite("BETO@correo.com", "EDITOR")).code()).isEqualTo("ALREADY_MEMBER");
        assertThat(Expect.thrown(ConflictException.class, () -> invite("ana@correo.com", "EDITOR")).code()).isEqualTo("ALREADY_MEMBER");
    }

    @Test
    void no_duplica_una_invitacion_pendiente_pero_si_tras_vencer_o_revocar() {
        InvitationView first = invite("nueva@correo.com", "VIEWER");
        assertThat(Expect.thrown(ConflictException.class, () -> invite("NUEVA@correo.com", "EDITOR")).code())
                .isEqualTo("INVITATION_PENDING");

        s.manageInvitations.revoke(ana.id(), ws.id(), first.invitation().id()).block();
        InvitationView second = invite("nueva@correo.com", "EDITOR");
        assertThat(token(second)).isNotEqualTo(token(first));

        s.clock.advance(Duration.ofDays(8));
        InvitationView third = invite("nueva@correo.com", "VIEWER");
        assertThat(third.invitation().expiresAt()).isAfter(second.invitation().expiresAt());
    }

    // ---- listar y revocar (dueño) ----

    @Test
    void lista_solo_las_pendientes_sin_enlace_la_mas_reciente_primero() {
        InvitationView old = invite("a@correo.com", "VIEWER");
        s.clock.advance(Duration.ofMinutes(5));
        InvitationView recent = invite("b@correo.com", "EDITOR");
        InvitationView revoked = invite("c@correo.com", "VIEWER");
        s.manageInvitations.revoke(ana.id(), ws.id(), revoked.invitation().id()).block();

        List<InvitationView> pending = s.manageInvitations.listPending(ana.id(), ws.id()).collectList().block();

        assertThat(pending).extracting(v -> v.invitation().id()).containsExactly(recent.invitation().id(), old.invitation().id());
        assertThat(pending).allSatisfy(v -> assertThat(v.link()).isNull());
    }

    @Test
    void las_vencidas_no_aparecen_como_pendientes() {
        invite("a@correo.com", "VIEWER");
        s.clock.advance(Duration.ofDays(8));
        assertThat(s.manageInvitations.listPending(ana.id(), ws.id()).collectList().block()).isEmpty();
    }

    @Test
    void solo_el_duenio_lista_y_revoca() {
        InvitationView view = invite("a@correo.com", "VIEWER");
        s.join(ws, beto, Role.EDITOR);
        assertThat(Expect.thrown(ForbiddenException.class, () -> s.manageInvitations.listPending(beto.id(), ws.id()).collectList().block()).code())
                .isEqualTo("ROLE_INSUFFICIENT");
        assertThat(Expect.thrown(ForbiddenException.class, () -> s.manageInvitations.revoke(beto.id(), ws.id(), view.invitation().id()).block()).code())
                .isEqualTo("ROLE_INSUFFICIENT");
    }

    @Test
    void revocar_invalida_el_token() {
        InvitationView view = invite("a@correo.com", "VIEWER");
        s.manageInvitations.revoke(ana.id(), ws.id(), view.invitation().id()).block();

        assertThat(Expect.thrown(NotFoundException.class, () -> s.preview.preview(token(view)).block()).code())
                .isEqualTo("TOKEN_INVALID_OR_EXPIRED");
    }

    @Test
    void no_se_revoca_lo_que_no_existe_en_el_espacio_o_ya_no_esta_pendiente() {
        InvitationView view = invite("a@correo.com", "VIEWER");
        Workspace other = s.ownedWorkspace(beto, "Otro");
        assertThat(Expect.thrown(NotFoundException.class,
                () -> s.manageInvitations.revoke(beto.id(), other.id(), view.invitation().id()).block()).code()).isEqualTo("NOT_FOUND");

        s.manageInvitations.revoke(ana.id(), ws.id(), view.invitation().id()).block();
        assertThat(Expect.thrown(NotFoundException.class,
                () -> s.manageInvitations.revoke(ana.id(), ws.id(), view.invitation().id()).block()).code()).isEqualTo("NOT_FOUND");
    }

    // ---- ver ----

    @Test
    void la_vista_previa_muestra_espacio_quien_invita_rol_y_si_el_correo_tiene_cuenta() {
        InvitationView known = invite("beto@correo.com", "EDITOR");
        InvitationView unknown = invite("sin.cuenta@correo.com", "VIEWER");

        InvitationPreviewView a = s.preview.preview(token(known)).block();
        assertThat(a.workspaceName()).isEqualTo("Hogar");
        assertThat(a.invitedBy()).isEqualTo("Ana Torres");
        assertThat(a.role()).isEqualTo(Role.EDITOR);
        assertThat(a.email()).isEqualTo("beto@correo.com");
        assertThat(a.hasAccount()).isTrue();
        assertThat(a.expiresAt()).isEqualTo(known.invitation().expiresAt());
        assertThat(s.preview.preview(token(unknown)).block().hasAccount()).isFalse();
    }

    @Test
    void token_inexistente_vencido_o_vacio_no_revela_nada() {
        InvitationView view = invite("beto@correo.com", "EDITOR");
        assertThat(Expect.thrown(NotFoundException.class, () -> s.preview.preview("otro-token").block()).code())
                .isEqualTo("TOKEN_INVALID_OR_EXPIRED");
        assertThat(Expect.thrown(ValidationException.class, () -> s.preview.preview("  ").block()).field()).isEqualTo("token");
        s.clock.advance(Duration.ofDays(8));
        assertThat(Expect.thrown(NotFoundException.class, () -> s.preview.preview(token(view)).block()).code())
                .isEqualTo("TOKEN_INVALID_OR_EXPIRED");
    }

    // ---- aceptar ----

    @Test
    void aceptar_crea_la_membresia_con_el_rol_invitado_y_consume_la_invitacion() {
        InvitationView view = invite("Beto@Correo.com", "EDITOR");

        WorkspaceView joined = s.accept.accept(beto.id(), token(view)).block();

        assertThat(joined.workspace().id()).isEqualTo(ws.id());
        assertThat(joined.role()).isEqualTo(Role.EDITOR);
        assertThat(s.memberships.find(beto.id(), ws.id()).block().role()).isEqualTo(Role.EDITOR);
        assertThat(s.invitations.all().get(0).acceptedAt()).isNotNull();
        assertThat(s.listWorkspaces.list(beto.id()).collectList().block()).hasSize(1);
    }

    @Test
    void el_token_sirve_una_sola_vez() {
        InvitationView view = invite("beto@correo.com", "VIEWER");
        s.accept.accept(beto.id(), token(view)).block();
        assertThat(Expect.thrown(NotFoundException.class, () -> s.accept.accept(beto.id(), token(view)).block()).code())
                .isEqualTo("TOKEN_INVALID_OR_EXPIRED");
    }

    @Test
    void con_otro_correo_se_rechaza_y_la_invitacion_sigue_valida() {
        InvitationView view = invite("beto@correo.com", "VIEWER");
        User carla = s.user("Carla", "carla@correo.com");

        ForbiddenException e = Expect.thrown(ForbiddenException.class, () -> s.accept.accept(carla.id(), token(view)).block());

        assertThat(e.code()).isEqualTo("INVITATION_EMAIL_MISMATCH");
        assertThat(s.memberships.find(carla.id(), ws.id()).block()).isNull();
        assertThat(s.invitations.all().get(0).isPending(s.clock.instant())).isTrue();
        s.accept.accept(beto.id(), token(view)).block();
        assertThat(s.memberships.find(beto.id(), ws.id()).block()).isNotNull();
    }

    @Test
    void una_invitacion_vencida_o_revocada_no_se_acepta() {
        InvitationView expired = invite("beto@correo.com", "VIEWER");
        s.clock.advance(Duration.ofDays(8));
        assertThat(Expect.thrown(NotFoundException.class, () -> s.accept.accept(beto.id(), token(expired)).block()).code())
                .isEqualTo("TOKEN_INVALID_OR_EXPIRED");

        InvitationView revoked = invite("beto@correo.com", "VIEWER");
        s.manageInvitations.revoke(ana.id(), ws.id(), revoked.invitation().id()).block();
        assertThat(Expect.thrown(NotFoundException.class, () -> s.accept.accept(beto.id(), token(revoked)).block()).code())
                .isEqualTo("TOKEN_INVALID_OR_EXPIRED");
        assertThat(s.memberships.find(beto.id(), ws.id()).block()).isNull();
    }

    @Test
    void quien_ya_es_miembro_recibe_already_member() {
        InvitationView view = invite("beto@correo.com", "EDITOR");
        s.join(ws, beto, Role.VIEWER);

        ConflictException e = Expect.thrown(ConflictException.class, () -> s.accept.accept(beto.id(), token(view)).block());

        assertThat(e.code()).isEqualTo("ALREADY_MEMBER");
        assertThat(s.memberships.find(beto.id(), ws.id()).block().role()).isEqualTo(Role.VIEWER);
    }

    // ---- rechazar ----

    @Test
    void rechazar_no_exige_sesion_e_invalida_el_token() {
        InvitationView view = invite("beto@correo.com", "VIEWER");

        s.decline.decline(token(view)).block();

        assertThat(s.invitations.all().get(0).revokedAt()).isNotNull();
        assertThat(Expect.thrown(NotFoundException.class, () -> s.preview.preview(token(view)).block()).code())
                .isEqualTo("TOKEN_INVALID_OR_EXPIRED");
        assertThat(Expect.thrown(NotFoundException.class, () -> s.accept.accept(beto.id(), token(view)).block()).code())
                .isEqualTo("TOKEN_INVALID_OR_EXPIRED");
        assertThat(Expect.thrown(NotFoundException.class, () -> s.decline.decline(token(view)).block()).code())
                .isEqualTo("TOKEN_INVALID_OR_EXPIRED");
    }

    // ---- mis invitaciones ----

    @Test
    void mis_invitaciones_son_las_pendientes_de_mi_correo_sin_las_de_espacios_donde_ya_estoy() {
        User dani = s.user("Dani", "dani@correo.com");
        Workspace negocio = s.ownedWorkspace(dani, "Negocio");
        Workspace taller = s.ownedWorkspace(dani, "Taller");
        invite("beto@correo.com", "EDITOR");
        invite("otra.persona@correo.com", "VIEWER");
        s.invite.invite(dani.id(), negocio.id(), new InviteMemberCommand("beto@correo.com", "VIEWER")).block();
        InvitationView declined = s.invite.invite(dani.id(), taller.id(), new InviteMemberCommand("beto@correo.com", "VIEWER")).block();
        s.decline.decline(token(declined)).block();

        List<InvitationPreviewView> mine = s.myInvitations.list(beto.id()).collectList().block();

        assertThat(mine).extracting(InvitationPreviewView::workspaceName).containsExactlyInAnyOrder("Hogar", "Negocio");
        assertThat(mine).allSatisfy(v -> assertThat(v.email()).isEqualTo("beto@correo.com"));

        s.join(negocio, beto, Role.VIEWER);
        assertThat(s.myInvitations.list(beto.id()).collectList().block())
                .extracting(InvitationPreviewView::workspaceName).containsExactly("Hogar");
    }

    @Test
    void el_correo_va_en_el_idioma_de_quien_lo_recibe_y_si_no_tiene_cuenta_en_el_de_quien_invita() {
        s.users.updateLanguage(beto.id(), Language.ENGLISH).block();
        invite("beto@correo.com", "EDITOR");
        invite("nueva@correo.com", "EDITOR");
        s.users.updateLanguage(ana.id(), Language.ENGLISH).block();
        invite("otra@correo.com", "VIEWER");
        assertThat(s.emails.sent()).extracting(EmailMessage::subject).containsExactly("Ana Torres invited you to “Hogar”",
                "Ana Torres te invitó a «Hogar»", "Ana Torres invited you to “Hogar”");
    }
}
