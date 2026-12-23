package com.finanzas.identity.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.domain.Member;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.User;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.util.List;
import org.junit.jupiter.api.Test;

class ManageMembersServiceTest {

    private final Scenario s = new Scenario();
    private final User ana = s.user("Ana Torres", "ana@correo.com");
    private final User beto = s.user("Beto Ruiz", "beto@correo.com");
    private final User carla = s.user("Carla Díaz", "carla@correo.com");
    private final Workspace ws = s.ownedWorkspace(ana, "Hogar");

    ManageMembersServiceTest() {
        s.join(ws, carla, Role.VIEWER);
        s.join(ws, beto, Role.EDITOR);
    }

    @Test
    void cualquier_miembro_lista_los_miembros_con_el_duenio_primero() {
        List<Member> list = s.members.list(carla.id(), ws.id()).collectList().block();

        assertThat(list).extracting(Member::name).containsExactly("Ana Torres", "Beto Ruiz", "Carla Díaz");
        assertThat(list.get(0).role()).isEqualTo(Role.OWNER);
        assertThat(list.get(0).email().value()).isEqualTo("ana@correo.com");
    }

    @Test
    void quien_no_es_miembro_no_puede_listar() {
        User intruso = s.user("Intruso", "intruso@correo.com");
        ForbiddenException e = Expect.thrown(ForbiddenException.class,
                () -> s.members.list(intruso.id(), ws.id()).collectList().block());
        assertThat(e.code()).isEqualTo("NOT_A_MEMBER");
    }

    @Test
    void el_duenio_cambia_el_rol_de_un_miembro() {
        Member changed = s.members.changeRole(ana.id(), ws.id(), carla.id(), "editor").block();

        assertThat(changed.role()).isEqualTo(Role.EDITOR);
        assertThat(changed.name()).isEqualTo("Carla Díaz");
        assertThat(s.memberships.find(carla.id(), ws.id()).block().role()).isEqualTo(Role.EDITOR);
    }

    @Test
    void solo_el_duenio_cambia_roles() {
        ForbiddenException e = Expect.thrown(ForbiddenException.class,
                () -> s.members.changeRole(beto.id(), ws.id(), carla.id(), "EDITOR").block());
        assertThat(e.code()).isEqualTo("ROLE_INSUFFICIENT");
        assertThat(s.memberships.find(carla.id(), ws.id()).block().role()).isEqualTo(Role.VIEWER);
    }

    @Test
    void el_rol_del_duenio_no_se_cambia() {
        BusinessRuleException e = Expect.thrown(BusinessRuleException.class,
                () -> s.members.changeRole(ana.id(), ws.id(), ana.id(), "EDITOR").block());
        assertThat(e.code()).isEqualTo("CANNOT_CHANGE_OWNER");
        assertThat(s.memberships.find(ana.id(), ws.id()).block().role()).isEqualTo(Role.OWNER);
    }

    @Test
    void no_se_puede_asignar_owner_ni_un_rol_desconocido() {
        for (String role : new String[] {"OWNER", "ADMIN", "", null}) {
            ValidationException e = Expect.thrown(ValidationException.class,
                    () -> s.members.changeRole(ana.id(), ws.id(), carla.id(), role).block());
            assertThat(e.field()).isEqualTo("role");
        }
        assertThat(s.memberships.find(carla.id(), ws.id()).block().role()).isEqualTo(Role.VIEWER);
    }

    @Test
    void cambiar_el_rol_de_quien_no_es_miembro_responde_member_not_found() {
        User intruso = s.user("Intruso", "intruso@correo.com");
        NotFoundException e = Expect.thrown(NotFoundException.class,
                () -> s.members.changeRole(ana.id(), ws.id(), intruso.id(), "EDITOR").block());
        assertThat(e.code()).isEqualTo("MEMBER_NOT_FOUND");
    }

    @Test
    void miembro_de_otro_espacio_no_se_toca_desde_este() {
        Workspace other = s.ownedWorkspace(beto, "Otro");
        User dani = s.user("Dani", "dani@correo.com");
        s.join(other, dani, Role.VIEWER);

        NotFoundException e = Expect.thrown(NotFoundException.class,
                () -> s.members.changeRole(ana.id(), ws.id(), dani.id(), "EDITOR").block());
        assertThat(e.code()).isEqualTo("MEMBER_NOT_FOUND");
        assertThat(s.memberships.find(dani.id(), other.id()).block().role()).isEqualTo(Role.VIEWER);
        assertThat(Expect.thrown(NotFoundException.class, () -> s.members.remove(ana.id(), ws.id(), dani.id()).block()).code())
                .isEqualTo("MEMBER_NOT_FOUND");
    }

    @Test
    void cualquiera_puede_salir_del_espacio_menos_el_dueno() {
        s.members.remove(carla.id(), ws.id(), carla.id()).block();
        assertThat(s.memberships.find(carla.id(), ws.id()).block()).isNull();
        assertThat(Expect.thrown(ForbiddenException.class, () -> s.members.remove(carla.id(), ws.id(), carla.id()).block()).code())
                .isEqualTo("NOT_A_MEMBER");
        assertThat(Expect.thrown(ForbiddenException.class, () -> s.members.remove(beto.id(), ws.id(), ana.id()).block()).code())
                .isEqualTo("ROLE_INSUFFICIENT");
        assertThat(Expect.thrown(BusinessRuleException.class, () -> s.members.remove(ana.id(), ws.id(), ana.id()).block()).code())
                .isEqualTo("CANNOT_REMOVE_OWNER");
        assertThat(s.changeEvents.published()).singleElement().extracting("entity", "action").containsExactly("member", "DELETE");
    }

    @Test
    void el_duenio_quita_a_un_miembro_que_pierde_el_acceso() {
        s.members.remove(ana.id(), ws.id(), carla.id()).block();

        assertThat(s.memberships.find(carla.id(), ws.id()).block()).isNull();
        ForbiddenException e = Expect.thrown(ForbiddenException.class, () -> s.getWorkspace.get(carla.id(), ws.id()).block());
        assertThat(e.code()).isEqualTo("NOT_A_MEMBER");
        assertThat(s.memberships.find(beto.id(), ws.id()).block()).isNotNull();
    }

    @Test
    void al_duenio_no_se_le_quita_y_solo_el_duenio_quita() {
        assertThat(Expect.thrown(BusinessRuleException.class, () -> s.members.remove(ana.id(), ws.id(), ana.id()).block()).code())
                .isEqualTo("CANNOT_REMOVE_OWNER");
        assertThat(Expect.thrown(ForbiddenException.class, () -> s.members.remove(beto.id(), ws.id(), carla.id()).block()).code())
                .isEqualTo("ROLE_INSUFFICIENT");
        assertThat(Expect.thrown(NotFoundException.class,
                () -> s.members.remove(ana.id(), ws.id(), s.user("Nadie", "nadie@correo.com").id()).block()).code())
                .isEqualTo("MEMBER_NOT_FOUND");
    }
}
