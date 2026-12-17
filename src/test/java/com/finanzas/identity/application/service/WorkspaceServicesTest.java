package com.finanzas.identity.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.WorkspaceCreatedEvent;
import com.finanzas.identity.application.port.in.CreateWorkspaceUseCase.CreateWorkspaceCommand;
import com.finanzas.identity.application.port.in.UpdateWorkspaceSettingsUseCase.UpdateSettingsCommand;
import com.finanzas.identity.application.port.in.WorkspaceView;
import com.finanzas.identity.domain.CardAccountingMode;
import com.finanzas.identity.domain.ModuleName;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.User;
import com.finanzas.identity.domain.WeekStart;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.ValidationException;
import java.util.List;
import org.junit.jupiter.api.Test;

class WorkspaceServicesTest {

    private final Scenario s = new Scenario();
    private final User ana = s.user("Ana Torres", "ana@correo.com");
    private final User beto = s.user("Beto Ruiz", "beto@correo.com");

    private CreateWorkspaceCommand create(String name, String currency, String zone) {
        return new CreateWorkspaceCommand(name, currency, zone, null, null, null);
    }

    private UpdateSettingsCommand settings(String name, String currency, String zone, String week, String mode, List<String> modules) {
        return new UpdateSettingsCommand(name, currency, zone, week, mode, modules);
    }

    // ---- crear ----

    @Test
    void crea_un_espacio_con_la_persona_como_duena_y_valores_por_defecto() {
        WorkspaceView view = s.createWorkspace.create(ana.id(), create("  Hogar ", "usd", "America/Bogota")).block();

        assertThat(view.role()).isEqualTo(Role.OWNER);
        Workspace ws = view.workspace();
        assertThat(ws.name()).isEqualTo("Hogar");
        assertThat(ws.baseCurrency().getCurrencyCode()).isEqualTo("USD");
        assertThat(ws.timezone().getId()).isEqualTo("America/Bogota");
        assertThat(ws.weekStartsOn()).isEqualTo(WeekStart.MONDAY);
        assertThat(ws.cardAccountingMode()).isEqualTo(CardAccountingMode.ON_PAYMENT);
        assertThat(ws.enabledModules()).hasSize(ModuleName.values().length);
        assertThat(s.memberships.all()).hasSize(1);
        assertThat(s.memberships.all().get(0).userId()).isEqualTo(ana.id());
        assertThat(s.memberships.all().get(0).role()).isEqualTo(Role.OWNER);
    }

    @Test
    void crea_con_los_valores_opcionales_indicados() {
        Workspace ws = s.createWorkspace.create(ana.id(), new CreateWorkspaceCommand("Negocio", "PEN", "America/Lima",
                "sunday", "on_purchase", List.of("SAVINGS", "reports"))).block().workspace();

        assertThat(ws.weekStartsOn()).isEqualTo(WeekStart.SUNDAY);
        assertThat(ws.cardAccountingMode()).isEqualTo(CardAccountingMode.ON_PURCHASE);
        assertThat(ws.enabledModules()).containsExactlyInAnyOrder(ModuleName.SAVINGS, ModuleName.REPORTS);
    }

    @Test
    void publica_el_evento_despues_de_crear() {
        Workspace ws = s.createWorkspace.create(ana.id(), create("Hogar", "PEN", "America/Lima")).block().workspace();

        assertThat(s.events.published()).hasSize(1);
        WorkspaceCreatedEvent event = (WorkspaceCreatedEvent) s.events.published().get(0);
        assertThat(event.workspaceId()).isEqualTo(ws.id());
        assertThat(event.ownerId()).isEqualTo(ana.id());
        assertThat(event.name()).isEqualTo("Hogar");
        assertThat(event.baseCurrency()).isEqualTo("PEN");
    }

    @Test
    void si_el_oyente_falla_el_espacio_queda_creado() {
        s.events.failWhenPublishing();
        WorkspaceView view = s.createWorkspace.create(ana.id(), create("Hogar", "PEN", "America/Lima")).block();
        assertThat(view.workspace().name()).isEqualTo("Hogar");
        assertThat(s.workspaces.all()).hasSize(1);
    }

    @Test
    void rechaza_datos_invalidos_indicando_el_campo_y_sin_crear_ni_publicar_nada() {
        String[][] cases = {
                {" ", "PEN", "America/Lima", "name"},
                {"Hogar", null, "America/Lima", "baseCurrency"},
                {"Hogar", "XYZ1", "America/Lima", "baseCurrency"},
                {"Hogar", "PEN", null, "timezone"},
                {"Hogar", "PEN", "Mars/Olympus", "timezone"},
        };
        for (String[] c : cases) {
            ValidationException e = Expect.thrown(ValidationException.class,
                    () -> s.createWorkspace.create(ana.id(), create(c[0], c[1], c[2])).block());
            assertThat(e.field()).isEqualTo(c[3]);
        }
        assertThat(Expect.thrown(ValidationException.class, () -> s.createWorkspace.create(ana.id(),
                new CreateWorkspaceCommand("Hogar", "PEN", "America/Lima", "FRIDAY", null, null)).block()).field())
                .isEqualTo("weekStartsOn");
        assertThat(Expect.thrown(ValidationException.class, () -> s.createWorkspace.create(ana.id(),
                new CreateWorkspaceCommand("Hogar", "PEN", "America/Lima", null, "NEVER", null)).block()).field())
                .isEqualTo("cardAccountingMode");
        assertThat(Expect.thrown(ValidationException.class, () -> s.createWorkspace.create(ana.id(),
                new CreateWorkspaceCommand("Hogar", "PEN", "America/Lima", null, null, List.of("MAGIC"))).block()).field())
                .isEqualTo("enabledModules");
        assertThat(s.workspaces.all()).isEmpty();
        assertThat(s.memberships.all()).isEmpty();
        assertThat(s.events.published()).isEmpty();
    }

    // ---- listar y consultar ----

    @Test
    void lista_solo_mis_espacios_con_mi_rol_en_cada_uno() {
        Workspace mine = s.ownedWorkspace(ana, "Hogar");
        Workspace shared = s.ownedWorkspace(beto, "Negocio de Beto");
        s.join(shared, ana, Role.VIEWER);
        s.ownedWorkspace(beto, "Privado de Beto");

        List<WorkspaceView> views = s.listWorkspaces.list(ana.id()).collectList().block();

        assertThat(views).hasSize(2);
        assertThat(views).extracting(v -> v.workspace().id()).containsExactlyInAnyOrder(mine.id(), shared.id());
        assertThat(views.stream().filter(v -> v.workspace().id().equals(shared.id())).findFirst().get().role())
                .isEqualTo(Role.VIEWER);
    }

    @Test
    void el_detalle_lo_ve_cualquier_miembro_con_su_rol() {
        Workspace ws = s.ownedWorkspace(ana, "Hogar");
        s.join(ws, beto, Role.VIEWER);

        assertThat(s.getWorkspace.get(ana.id(), ws.id()).block().role()).isEqualTo(Role.OWNER);
        assertThat(s.getWorkspace.get(beto.id(), ws.id()).block().role()).isEqualTo(Role.VIEWER);
    }

    @Test
    void el_detalle_de_un_espacio_ajeno_responde_not_a_member() {
        Workspace ws = s.ownedWorkspace(ana, "Hogar");
        ForbiddenException e = Expect.thrown(ForbiddenException.class, () -> s.getWorkspace.get(beto.id(), ws.id()).block());
        assertThat(e.code()).isEqualTo("NOT_A_MEMBER");
    }

    // ---- ajustes ----

    @Test
    void el_duenio_cambia_solo_los_ajustes_enviados() {
        Workspace ws = s.ownedWorkspace(ana, "Hogar");

        WorkspaceView view = s.updateSettings.update(ana.id(), ws.id(),
                settings("Casa", "usd", null, "SUNDAY", null, List.of("SAVINGS"))).block();

        assertThat(view.role()).isEqualTo(Role.OWNER);
        Workspace updated = s.workspaces.findById(ws.id()).block();
        assertThat(updated.name()).isEqualTo("Casa");
        assertThat(updated.baseCurrency().getCurrencyCode()).isEqualTo("USD");
        assertThat(updated.timezone().getId()).isEqualTo("America/Lima");
        assertThat(updated.weekStartsOn()).isEqualTo(WeekStart.SUNDAY);
        assertThat(updated.cardAccountingMode()).isEqualTo(CardAccountingMode.ON_PAYMENT);
        assertThat(updated.enabledModules()).containsExactly(ModuleName.SAVINGS);
    }

    @Test
    void un_cuerpo_vacio_no_cambia_nada() {
        Workspace ws = s.ownedWorkspace(ana, "Hogar");
        s.updateSettings.update(ana.id(), ws.id(), settings(null, null, null, null, null, null)).block();
        assertThat(s.workspaces.findById(ws.id()).block()).isEqualTo(ws);
    }

    @Test
    void editor_y_visualizador_no_pueden_cambiar_ajustes() {
        Workspace ws = s.ownedWorkspace(ana, "Hogar");
        User carla = s.user("Carla", "carla@correo.com");
        s.join(ws, beto, Role.EDITOR);
        s.join(ws, carla, Role.VIEWER);

        for (User user : List.of(beto, carla)) {
            ForbiddenException e = Expect.thrown(ForbiddenException.class,
                    () -> s.updateSettings.update(user.id(), ws.id(), settings("Hack", null, null, null, null, null)).block());
            assertThat(e.code()).isEqualTo("ROLE_INSUFFICIENT");
        }
        assertThat(s.workspaces.findById(ws.id()).block().name()).isEqualTo("Hogar");
    }

    @Test
    void quien_no_es_miembro_no_puede_cambiar_ajustes() {
        Workspace ws = s.ownedWorkspace(ana, "Hogar");
        ForbiddenException e = Expect.thrown(ForbiddenException.class,
                () -> s.updateSettings.update(beto.id(), ws.id(), settings("Hack", null, null, null, null, null)).block());
        assertThat(e.code()).isEqualTo("NOT_A_MEMBER");
    }

    @Test
    void un_ajuste_invalido_no_cambia_nada() {
        Workspace ws = s.ownedWorkspace(ana, "Hogar");
        ValidationException e = Expect.thrown(ValidationException.class,
                () -> s.updateSettings.update(ana.id(), ws.id(), settings("Casa", "ZZZZ", null, null, null, null)).block());
        assertThat(e.field()).isEqualTo("baseCurrency");
        assertThat(s.workspaces.findById(ws.id()).block().name()).isEqualTo("Hogar");
    }
}
