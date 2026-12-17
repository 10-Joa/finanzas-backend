package com.finanzas.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.ValidationException;
import org.junit.jupiter.api.Test;

class RoleTest {

    @Test
    void solo_editor_y_viewer_se_pueden_asignar() {
        assertThat(Role.OWNER.isAssignable()).isFalse();
        assertThat(Role.EDITOR.isAssignable()).isTrue();
        assertThat(Role.VIEWER.isAssignable()).isTrue();
    }

    @Test
    void interpreta_el_texto_sin_distinguir_mayusculas() {
        assertThat(Role.parseAssignable(" editor ", "role")).isEqualTo(Role.EDITOR);
        assertThat(Role.parseAssignable("VIEWER", "role")).isEqualTo(Role.VIEWER);
    }

    @Test
    void rechaza_owner_vacio_y_desconocido_indicando_el_campo() {
        for (String bad : new String[] {"OWNER", "", "  ", null, "ADMIN"}) {
            ValidationException e = Expect.thrown(ValidationException.class, () -> Role.parseAssignable(bad, "role"));
            assertThat(e.field()).isEqualTo("role");
            assertThat(e.code()).isEqualTo("VALIDATION_ERROR");
        }
    }
}
