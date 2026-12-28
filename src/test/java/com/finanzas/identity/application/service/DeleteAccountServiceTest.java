package com.finanzas.identity.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.application.port.in.DeleteAccountUseCase.SpaceChoice;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.Invitation;
import com.finanzas.identity.domain.PromisedSpace;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.SpaceDecision;
import com.finanzas.identity.domain.User;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.identity.support.Expect;
import com.finanzas.identity.support.FakePasswordHasher;
import com.finanzas.identity.support.InMemoryAccountDeletionRepository;
import com.finanzas.identity.support.InMemoryRefreshTokenRepository;
import com.finanzas.identity.support.TestProperties;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.TooManyRequestsException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Pedir la eliminación. Lo que ocurre al llegar el día se prueba con PostgreSQL en AccountDeletionTest. */
class DeleteAccountServiceTest {

    private final Scenario s = new Scenario();
    private final InMemoryAccountDeletionRepository deletions = s.deletions;
    private final InMemoryRefreshTokenRepository sessions = new InMemoryRefreshTokenRepository();
    private final DeleteAccountService service = new DeleteAccountService(s.users, s.memberships, s.workspaces, deletions, s.access,
            s.invitations, sessions, s.passwords, s.handover,
            s.tx, List.of(), s.heirs(s.emails), s.lostHeirs, s.notices, TestProperties.defaults(), s.clock);
    private final User ana = person("Ana", "ana@correo.com", true);
    private final User beto = person("Beto", "beto@correo.com", true);
    private final Workspace alone = s.ownedWorkspace(ana, "Solo mío");
    private final Workspace home = s.ownedWorkspace(ana, "Hogar");

    DeleteAccountServiceTest() {
        s.join(home, beto, Role.VIEWER);
    }

    private User person(String name, String email, boolean verified) {
        User user = User.register(new EmailAddress(email), FakePasswordHasher.hashOf("MiClave2026"), name);
        return s.users.save(verified ? user.withEmailVerified(s.clock.instant()) : user).block();
    }

    private static SpaceChoice delete(Workspace space) {
        return new SpaceChoice(space.id().value(), "DELETE", null, null);
    }

    private static SpaceChoice transfer(Workspace space, UserId heir) {
        return new SpaceChoice(space.id().value(), "TRANSFER", heir == null ? null : heir.value(), null);
    }

    private void request(SpaceChoice... choices) {
        service.request(ana.id(), "MiClave2026", List.of(choices)).block();
    }

    @Test
    void queda_programada_para_dentro_de_14_dias_y_avisa_por_correo() {
        Instant at = s.clock.instant().plus(Duration.ofDays(14));
        assertThat(service.request(ana.id(), "MiClave2026", List.of(transfer(home, beto.id()))).block().deletionAt()).isEqualTo(at);
        assertThat(deletions.at).isEqualTo(at);
        assertThat(deletions.decisions).containsExactly(new SpaceDecision(home.id(), beto.id()));
        assertThat(s.emails.sent()).filteredOn(mail -> mail.to().equals("ana@correo.com")).singleElement().satisfies(mail -> {
            assertThat(mail.subject()).contains("21 de diciembre de 2026");
        });
    }

    @Test
    void sin_la_contrasena_correcta_no_se_programa() {
        BusinessRuleException e = Expect.thrown(BusinessRuleException.class,
                () -> service.request(ana.id(), "otra", List.of(delete(home))).block());
        assertThat(e.code()).isEqualTo("CURRENT_PASSWORD_INCORRECT");
        Expect.thrown(ValidationException.class, () -> service.request(ana.id(), "", List.of(delete(home))).block());
        assertThat(deletions.at).isNull();
        assertThat(s.emails.sent()).isEmpty();
    }

    @Test
    void no_se_puede_adivinar_la_contrasena() {
        for (int i = 0; i < 10; i++) {
            Expect.thrown(BusinessRuleException.class, () -> service.request(ana.id(), "otra", List.of()).block());
        }
        Expect.thrown(TooManyRequestsException.class, () -> service.request(ana.id(), "MiClave2026", List.of(delete(home))).block());
        s.clock.advance(Duration.ofMinutes(16));
        request(delete(home));
        assertThat(deletions.at).isNotNull();
    }

    @Test
    void acertar_no_gasta_intentos() {
        for (int i = 0; i < 12; i++) {
            request(delete(home));
        }
        assertThat(deletions.at).isNotNull();
    }

    @Test
    void cada_espacio_con_mas_miembros_exige_decidir() {
        BusinessRuleException e = Expect.thrown(BusinessRuleException.class, () -> request(delete(alone)));
        assertThat(e.code()).isEqualTo("SPACE_DECISION_REQUIRED");
        assertThat(e.getMessage()).contains("Hogar");
        assertThat(deletions.at).isNull();
    }

    @Test
    void solo_decide_sobre_sus_espacios_y_solo_los_pasa_a_un_miembro() {
        Workspace others = s.ownedWorkspace(beto, "De Beto");
        Expect.thrown(ForbiddenException.class, () -> request(delete(home), delete(others)));
        s.join(others, ana, Role.EDITOR);
        Expect.thrown(ForbiddenException.class, () -> request(delete(home), delete(others)));
        Expect.thrown(NotFoundException.class, () -> request(transfer(home, new UserId(UUID.randomUUID()))));
        assertThat(deletions.at).isNull();
    }

    @Test
    void una_decision_mal_formada_no_se_guarda() {
        for (List<SpaceChoice> bad : List.of(
                List.of(transfer(home, null)), List.of(transfer(home, ana.id())), List.of(delete(home), delete(home)),
                List.of(new SpaceChoice(home.id().value(), "DELETE", beto.id().value(), null)),
                List.of(new SpaceChoice(home.id().value(), "REGALAR", beto.id().value(), null)), List.of(new SpaceChoice(null, "DELETE", null, null)))) {
            Expect.thrown(ValidationException.class, () -> service.request(ana.id(), "MiClave2026", bad).block());
        }
        assertThat(deletions.at).isNull();
    }

    @Test
    void sin_confirmar_el_correo_no_se_escribe_a_esa_direccion() {
        User luis = person("Luis", "luis@correo.com", false);
        service.request(luis.id(), "MiClave2026", null).block();
        assertThat(deletions.at).isNotNull();
        assertThat(s.emails.sent()).isEmpty();
    }

    @Test
    void cambiar_lo_elegido_no_mueve_la_fecha_ni_vuelve_a_escribir() {
        request(delete(home));
        Instant first = deletions.at;
        s.users.save(ana.withDeletion(first)).block();
        s.clock.advance(Duration.ofDays(3));
        assertThat(service.request(ana.id(), "MiClave2026", List.of(transfer(home, beto.id()))).block().deletionAt()).isEqualTo(first);
        assertThat(deletions.at).isEqualTo(first);
        assertThat(deletions.decisions).containsExactly(new SpaceDecision(home.id(), beto.id()));
        assertThat(sentTo("ana@correo.com")).hasSize(1);
    }

    private List<String> sentTo(String address) {
        return s.emails.sent().stream().filter(mail -> mail.to().equals(address)).map(mail -> mail.subject()).toList();
    }

    @Test
    void a_la_persona_elegida_le_llega_un_correo_y_solo_una_vez() {
        s.users.save(beto.withEmailVerified(s.clock.instant())).block();
        request(delete(home));
        assertThat(sentTo("beto@correo.com")).isEmpty();
        request(transfer(home, beto.id()));
        request(transfer(home, beto.id()));
        assertThat(sentTo("beto@correo.com")).containsExactly("Ana te pasará «Hogar»");
    }

    @Test
    void si_no_confirmo_su_correo_no_se_escribe_a_la_persona_elegida() {
        User luis = person("Luis", "luis@correo.com", false);
        s.join(home, luis, Role.EDITOR);
        request(transfer(home, luis.id()));
        assertThat(sentTo("luis@correo.com")).isEmpty();
    }

    @Test
    void si_la_persona_elegida_pide_su_baja_se_avisa_al_dueno_una_vez() {
        deletions.promises = List.of(new PromisedSpace(home.id(), "Hogar", ana.id(), s.clock.instant().plus(Duration.ofDays(3)), false));
        service.request(beto.id(), "MiClave2026", null).block();
        assertThat(sentTo("ana@correo.com")).containsExactly("Elige a otra persona para «Hogar»");
        s.users.save(beto.withDeletion(deletions.at)).block();
        service.request(beto.id(), "MiClave2026", null).block();
        assertThat(sentTo("ana@correo.com")).hasSize(1);
        // Le quedaban 3 días justos: no se mueve
        assertThat(deletions.postponed).isEmpty();
    }

    @Test
    void si_faltaba_poco_el_dueno_tiene_3_dias_para_elegir_y_el_correo_lleva_la_fecha_nueva() {
        Instant soon = s.clock.instant().plus(Duration.ofDays(3)).minusSeconds(1);
        deletions.promises = List.of(new PromisedSpace(home.id(), "Hogar", ana.id(), soon, false));
        service.request(beto.id(), "MiClave2026", null).block();
        assertThat(deletions.postponed).containsExactly(Map.entry(ana.id(), s.clock.instant().plus(Duration.ofDays(3))));
        assertThat(s.emails.sent()).filteredOn(mail -> mail.to().equals("ana@correo.com")).singleElement()
                .satisfies(mail -> assertThat(mail.text()).contains("para todos el 10 de diciembre de 2026", "Faltaba poco"));
    }

    private static SpaceChoice outsider(Workspace space, String email) {
        return new SpaceChoice(space.id().value(), "INVITE", null, email);
    }

    @Test
    void a_alguien_de_fuera_le_llega_el_enlace_con_el_dia_y_al_dueno_si_acepta() {
        request(outsider(home, "eva@correo.com"));
        assertThat(s.emails.sent()).filteredOn(mail -> mail.to().equals("eva@correo.com")).singleElement().satisfies(mail -> {
            assertThat(mail.subject()).isEqualTo("Ana quiere pasarte «Hogar»");
            assertThat(mail.text()).contains("entrarás como Editor", "será tuyo el 21 de diciembre de 2026", "/invitations#token=");
        });
        User eva = person("Eva", "eva@correo.com", true);
        s.users.save(ana.withDeletion(deletions.at)).block();
        String text = s.emails.sent().stream().filter(mail -> mail.to().equals("eva@correo.com")).findFirst().orElseThrow().text();
        s.accept.accept(eva.id(), Scenario.tokenOf(text).split("\\s")[0]).block();
        assertThat(deletions.decisions).containsExactly(new SpaceDecision(home.id(), eva.id()));
        assertThat(sentTo("ana@correo.com")).contains("Eva aceptó quedarse con «Hogar»");
    }

    /** Con más de 3 espacios el límite de correos por persona no estorba: es uno solo. */
    @Test
    void varios_espacios_a_la_misma_persona_son_un_solo_correo() {
        Workspace[] more = {s.ownedWorkspace(ana, "Playa"), s.ownedWorkspace(ana, "Oficina"), s.ownedWorkspace(ana, "Viajes")};
        request(outsider(home, "eva@correo.com"), outsider(more[0], "EVA@correo.com"), outsider(more[1], "eva@correo.com"), outsider(more[2], "eva@correo.com"));
        assertThat(s.emails.sent()).filteredOn(mail -> mail.to().equals("eva@correo.com")).singleElement().satisfies(mail -> {
            assertThat(mail.subject()).isEqualTo("Ana quiere pasarte «Hogar», «Playa», «Oficina» y «Viajes»");
            assertThat(mail.text()).contains("los espacios «Hogar», «Playa»", "serán tuyos el");
        });
        assertThat(deletions.decisions).hasSize(4).allMatch(decision -> decision.invitationId() != null);
    }

    @Test
    void al_recuperar_la_cuenta_se_entera_quien_iba_a_recibir_los_espacios() {
        Workspace beach = s.ownedWorkspace(ana, "Playa");
        Workspace office = s.ownedWorkspace(ana, "Oficina");
        s.join(beach, beto, Role.EDITOR);
        request(transfer(home, beto.id()), transfer(beach, beto.id()),
                outsider(office, "eva@correo.com"));
        s.emails.sent().clear();
        service.cancel(ana.id()).block();
        assertThat(s.emails.sent()).hasSize(2);
        assertThat(s.emails.sent()).filteredOn(mail -> mail.to().equals("beto@correo.com")).singleElement()
                .satisfies(mail -> assertThat(mail.text()).contains("Ana recuperó su cuenta", "«Hogar» y «Playa»", "Ya no serán tuyos"));
        assertThat(s.emails.sent()).filteredOn(mail -> mail.to().equals("eva@correo.com")).singleElement()
                .satisfies(mail -> assertThat(mail.text()).contains("se queda con «Oficina». Ya no será tuyo", "ya no sirve"));
    }

    @Test
    void al_elegir_a_otra_persona_se_entera_solo_quien_deja_de_recibirlo() {
        Workspace office = s.ownedWorkspace(ana, "Oficina");
        request(transfer(home, beto.id()), outsider(office, "eva@correo.com"));
        s.users.save(ana.withDeletion(deletions.at)).block();
        s.emails.sent().clear();
        // A Eva se le repite la invitación: sigue siendo la elegida
        request(outsider(home, "luz@correo.com"), outsider(office, "eva@correo.com"));
        assertThat(s.emails.sent()).filteredOn(mail -> mail.subject().contains("ya no pasará")).singleElement().satisfies(mail -> {
            assertThat(mail.to()).isEqualTo("beto@correo.com");
            assertThat(mail.subject()).isEqualTo("«Hogar» ya no pasará a ti");
            assertThat(mail.text()).contains("Ana cambió lo que eligió para «Hogar»");
        });
    }

    /** Salió, rechazó o no confirmó su correo: no espera nada, o no se sabe si es suyo. */
    @Test
    void a_quien_ya_no_lo_esperaba_no_se_le_escribe() {
        User luis = person("Luis", "luis@correo.com", false);
        Workspace beach = s.ownedWorkspace(ana, "Playa");
        Workspace office = s.ownedWorkspace(ana, "Oficina");
        s.join(beach, luis, Role.EDITOR);
        request(transfer(home, beto.id()), transfer(beach, luis.id()),
                outsider(office, "eva@correo.com"));
        s.memberships.remove(home.id(), beto.id()).block();
        deletions.decisions.stream().filter(d -> d.invitationId() != null).forEach(d -> s.invitations.markRevoked(d.invitationId(), s.clock.instant()).block());
        s.emails.sent().clear();
        service.cancel(ana.id()).block();
        assertThat(s.emails.sent()).isEmpty();
    }

    /** En uno ya estaba y al otro se le invita: es la misma persona y el mismo motivo. */
    @Test
    void invitar_a_un_espacio_y_pasarle_otro_es_un_solo_correo() {
        Workspace beach = s.ownedWorkspace(ana, "Playa");
        request(transfer(home, beto.id()), outsider(beach, "beto@correo.com"));
        assertThat(s.emails.sent()).filteredOn(mail -> mail.to().equals("beto@correo.com")).singleElement().satisfies(mail -> {
            assertThat(mail.subject()).isEqualTo("Ana quiere pasarte «Playa» y «Hogar»");
            assertThat(mail.text()).contains("quedes con el espacio «Playa»", "Además, ese mismo día será tuyo «Hogar», donde ya estás", "/invitations#token=");
        });
    }

    @Test
    void lo_que_recibe_otra_persona_no_sale_en_su_invitacion() {
        Workspace beach = s.ownedWorkspace(ana, "Playa");
        request(transfer(home, beto.id()), outsider(beach, "eva@correo.com"));
        assertThat(sentTo("eva@correo.com")).containsExactly("Ana quiere pasarte «Playa»");
        assertThat(sentTo("beto@correo.com")).containsExactly("Ana te pasará «Hogar»");
    }

    @Test
    void pasar_dos_espacios_a_un_miembro_es_un_solo_correo() {
        Workspace beach = s.ownedWorkspace(ana, "Playa");
        s.join(beach, beto, Role.EDITOR);
        request(transfer(home, beto.id()), transfer(beach, beto.id()));
        assertThat(s.emails.sent()).filteredOn(mail -> mail.to().equals("beto@correo.com")).singleElement().satisfies(mail -> {
            assertThat(mail.subject()).isEqualTo("Ana te pasará «Hogar» y «Playa»");
            assertThat(mail.text()).contains("los espacios «Hogar» y «Playa». Serán tuyos el");
        });
    }

    @Test
    void si_se_va_quien_iba_a_recibir_dos_cada_dueno_recibe_un_solo_correo() {
        Workspace beach = s.ownedWorkspace(ana, "Playa");
        User luz = person("Luz", "luz@correo.com", true);
        Workspace office = s.ownedWorkspace(luz, "Oficina");
        Instant day = s.clock.instant().plus(Duration.ofDays(9));
        deletions.promises = List.of(new PromisedSpace(home.id(), "Hogar", ana.id(), day, false), new PromisedSpace(office.id(), "Oficina", luz.id(), day, false),
                new PromisedSpace(beach.id(), "Playa", ana.id(), day, false));
        service.request(beto.id(), "MiClave2026", List.of()).block();
        assertThat(sentTo("ana@correo.com")).containsExactly("Elige a otra persona para «Hogar» y «Playa»");
        assertThat(sentTo("luz@correo.com")).containsExactly("Elige a otra persona para «Oficina»");
    }

    @Test
    void si_rechaza_el_dueno_se_entera_por_correo() {
        s.invitations.save(Invitation.forHeir(UUID.randomUUID(), home.id(), new EmailAddress("eva@correo.com"), s.tokens.hash("x"), ana.id(),
                s.clock.instant(), s.clock.instant().plus(Duration.ofDays(9)))).block();
        deletions.promises = List.of(new PromisedSpace(home.id(), "Hogar", ana.id(), s.clock.instant().plus(Duration.ofDays(9)), false));
        s.decline.decline("x").block();
        assertThat(s.emails.sent()).singleElement().satisfies(mail -> assertThat(mail.text()).contains("eva@correo.com", "pero rechazó la invitación"));
    }

    /** Nadie más verá el enlace: guardarlo sin que llegue sería borrar el espacio sin decirlo. */
    @Test
    void si_la_invitacion_no_sale_no_se_programa_nada() {
        DeleteAccountService failing = new DeleteAccountService(s.users, s.memberships, s.workspaces, deletions, s.access, s.invitations, sessions,
                s.passwords, s.handover, s.tx, List.of(), s.heirs(message -> Mono.error(new IllegalStateException("smtp caído"))), s.lostHeirs, s.notices,
                TestProperties.defaults(), s.clock);
        BusinessRuleException e = Expect.thrown(BusinessRuleException.class,
                () -> failing.request(ana.id(), "MiClave2026", List.of(outsider(home, "eva@correo.com"))).block());
        assertThat(e.code()).isEqualTo("INVITATION_NOT_SENT");
        assertThat(deletions.at).isNull();
    }

    @Test
    void sin_confirmar_su_correo_no_invita_a_nadie() {
        User luis = person("Luis", "luis@correo.com", false);
        Workspace own = s.ownedWorkspace(luis, "De Luis");
        Expect.thrown(ForbiddenException.class, () -> service.request(luis.id(), "MiClave2026", List.of(outsider(own, "eva@correo.com"))).block());
        assertThat(s.emails.sent()).isEmpty();
    }

    @Test
    void con_un_plazo_mas_corto_no_se_espera_mas_que_el() {
        LostHeirs heirs = new LostHeirs(deletions, TestProperties.withDeletionGrace(Duration.ofMinutes(1)), s.clock);
        heirs.giveTime(Flux.just(new PromisedSpace(home.id(), "Hogar", ana.id(), s.clock.instant(), false))).block();
        assertThat(deletions.postponed).containsValue(s.clock.instant().plus(Duration.ofMinutes(1)));
    }

    @Test
    void si_la_persona_elegida_sale_del_espacio_se_avisa_al_dueno() {
        deletions.promises = List.of(new PromisedSpace(home.id(), "Hogar", ana.id(), s.clock.instant().plus(Duration.ofDays(3)), false),
                new PromisedSpace(alone.id(), "Otro", ana.id(), s.clock.instant(), false));
        s.members.remove(beto.id(), home.id(), beto.id()).block();
        assertThat(sentTo("ana@correo.com")).containsExactly("Elige a otra persona para «Hogar»");
    }

    @Test
    void si_la_quita_el_dueno_o_ya_se_habia_avisado_no_se_escribe_otra_vez() {
        deletions.promises = List.of(new PromisedSpace(home.id(), "Hogar", ana.id(), s.clock.instant(), false));
        s.members.remove(ana.id(), home.id(), beto.id()).block();
        s.join(home, beto, Role.VIEWER);
        s.users.save(beto.withDeletion(s.clock.instant())).block();
        s.members.remove(beto.id(), home.id(), beto.id()).block();
        assertThat(s.emails.sent()).isEmpty();
    }

    @Test
    void no_se_pasa_a_quien_tambien_se_va() {
        s.users.save(beto.withDeletion(s.clock.instant())).block();
        BusinessRuleException e = Expect.thrown(BusinessRuleException.class, () -> request(transfer(home, beto.id())));
        assertThat(e.code()).isEqualTo("NEW_OWNER_LEAVING");
        assertThat(deletions.at).isNull();
    }

    /** Entre buscar las cuentas y eliminar una, la persona pudo conservarla. */
    @Test
    void si_se_arrepiente_en_el_ultimo_momento_no_se_borra() {
        deletions.due = List.of(ana.id());
        assertThat(service.eraseDue().block()).isZero();
        assertThat(deletions.erased).isEmpty();
        assertThat(s.memberships.find(ana.id(), home.id()).block().role()).isEqualTo(Role.OWNER);

        s.users.save(beto.withDeletion(s.clock.instant())).block();
        deletions.due = List.of(beto.id());
        assertThat(service.eraseDue().block()).isOne();
        assertThat(deletions.erased).containsExactly(beto.id());
    }

    @Test
    void el_nombre_de_una_cuenta_eliminada_no_dice_quien_era() {
        User erased = ana.erased(s.clock.instant());
        assertThat(erased.name()).matches("Usuario eliminado \\d{8}").isEqualTo(ana.erased(Instant.EPOCH).name())
                .isNotEqualTo(beto.erased(s.clock.instant()).name());
        assertThat(erased.id()).isEqualTo(ana.id());
        assertThat(erased.email().value()).doesNotContain("ana@");
        assertThat(erased.isEnabled()).isFalse();
    }

    @Test
    void cambiar_de_idea_muchas_veces_no_llena_el_buzon_de_nadie_ni_gasta_el_cupo_de_los_demas() {
        for (int i = 0; i < 30; i++) {
            request(transfer(home, beto.id()));
            request(delete(home));
        }
        assertThat(sentTo("beto@correo.com")).hasSizeLessThanOrEqualTo(3);
        User carla = person("Carla", "carla@correo.com", true);
        service.request(carla.id(), "MiClave2026", List.of()).block();
        assertThat(sentTo("carla@correo.com")).hasSize(1);
    }
}
