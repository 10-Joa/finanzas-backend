package com.finanzas.identity.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.CardCriterion;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettings;
import com.finanzas.identity.domain.CardAccountingMode;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.User;
import com.finanzas.identity.domain.WeekStart;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.DayOfWeek;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WorkspaceSettingsServiceTest {

    private final Scenario s = new Scenario();
    private final WorkspaceSettingsService service = new WorkspaceSettingsService(s.workspaces);

    @Test
    void entrega_la_moneda_base_y_la_zona_horaria_del_espacio() {
        User ana = s.user("Ana", "ana@correo.com");
        Workspace ws = s.ownedWorkspace(ana, "Hogar");

        WorkspaceSettings settings = service.find(ws.id()).block();

        assertThat(settings.workspaceId()).isEqualTo(ws.id());
        assertThat(settings.baseCurrency().getCurrencyCode()).isEqualTo("PEN");
        assertThat(settings.timezone().getId()).isEqualTo("America/Lima");
    }

    @Test
    void entrega_el_inicio_de_semana_y_el_criterio_de_tarjetas() {
        User ana = s.user("Ana", "ana@correo.com");
        Workspace ws = s.ownedWorkspace(ana, "Hogar");

        assertThat(service.find(ws.id()).block().weekStartsOn()).isEqualTo(DayOfWeek.MONDAY);
        assertThat(service.find(ws.id()).block().cardCriterion()).isEqualTo(CardCriterion.ON_PAYMENT);

        s.workspaces.update(ws.withSettings(null, null, null, WeekStart.SUNDAY, CardAccountingMode.ON_PURCHASE, null)).block();

        assertThat(service.find(ws.id()).block().weekStartsOn()).isEqualTo(DayOfWeek.SUNDAY);
        assertThat(service.find(ws.id()).block().cardCriterion()).isEqualTo(CardCriterion.ON_PURCHASE);
    }

    @Test
    void lo_programado_actua_a_nombre_del_dueno_del_espacio() {
        User ana = s.user("Ana", "ana@correo.com");
        User beto = s.user("Beto", "beto@correo.com");
        Workspace ws = s.ownedWorkspace(ana, "Hogar");
        s.join(ws, beto, Role.EDITOR);
        WorkspaceAccessService access = new WorkspaceAccessService(s.memberships);

        assertThat(access.ownerOf(ws.id()).block()).isEqualTo(new WorkspaceAccess(ws.id(), ana.id(), WorkspaceRole.OWNER));
        assertThat(access.ownerOf(new WorkspaceId(UUID.randomUUID())).block()).isNull();
    }

    @Test
    void un_espacio_que_no_existe_no_tiene_ajustes() {
        assertThat(service.find(new WorkspaceId(UUID.randomUUID())).block()).isNull();
    }
}
