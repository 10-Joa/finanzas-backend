package com.finanzas.identity.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.WorkspaceSettings;
import com.finanzas.identity.domain.User;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.shared.domain.WorkspaceId;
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
    void un_espacio_que_no_existe_no_tiene_ajustes() {
        assertThat(service.find(new WorkspaceId(UUID.randomUUID())).block()).isNull();
    }
}
