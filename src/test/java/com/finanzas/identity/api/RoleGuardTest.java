package com.finanzas.identity.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RoleGuardTest {

    private static WorkspaceAccess access(WorkspaceRole role) {
        return new WorkspaceAccess(new WorkspaceId(UUID.randomUUID()), new UserId(UUID.randomUUID()), role);
    }

    @Test
    void la_jerarquia_es_owner_editor_viewer() {
        assertThat(WorkspaceRole.OWNER.allows(WorkspaceRole.OWNER)).isTrue();
        assertThat(WorkspaceRole.OWNER.allows(WorkspaceRole.EDITOR)).isTrue();
        assertThat(WorkspaceRole.OWNER.allows(WorkspaceRole.VIEWER)).isTrue();
        assertThat(WorkspaceRole.EDITOR.allows(WorkspaceRole.OWNER)).isFalse();
        assertThat(WorkspaceRole.EDITOR.allows(WorkspaceRole.EDITOR)).isTrue();
        assertThat(WorkspaceRole.EDITOR.allows(WorkspaceRole.VIEWER)).isTrue();
        assertThat(WorkspaceRole.VIEWER.allows(WorkspaceRole.EDITOR)).isFalse();
        assertThat(WorkspaceRole.VIEWER.allows(WorkspaceRole.VIEWER)).isTrue();
    }

    @Test
    void deja_pasar_si_el_rol_alcanza_y_devuelve_el_mismo_acceso() {
        WorkspaceAccess owner = access(WorkspaceRole.OWNER);
        assertThat(RoleGuard.require(owner, WorkspaceRole.EDITOR)).isSameAs(owner);
        assertThat(RoleGuard.require(access(WorkspaceRole.EDITOR), WorkspaceRole.EDITOR)).isNotNull();
        assertThat(RoleGuard.require(access(WorkspaceRole.VIEWER), WorkspaceRole.VIEWER)).isNotNull();
    }

    @Test
    void responde_role_insufficient_si_no_alcanza() {
        ForbiddenException e = Expect.thrown(ForbiddenException.class,
                () -> RoleGuard.require(access(WorkspaceRole.VIEWER), WorkspaceRole.EDITOR));
        assertThat(e.code()).isEqualTo("ROLE_INSUFFICIENT");
        assertThat(Expect.thrown(ForbiddenException.class,
                () -> RoleGuard.require(access(WorkspaceRole.EDITOR), WorkspaceRole.OWNER)).code()).isEqualTo("ROLE_INSUFFICIENT");
    }
}
