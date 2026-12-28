package com.finanzas.identity.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.domain.AccentColor;
import com.finanzas.identity.domain.User;
import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UpdateProfileServiceTest {

    private final Scenario s = new Scenario();
    private final UpdateProfileService service = new UpdateProfileService(s.users);
    private final User ana = s.user("Mi cuenta", "ana@correo.com");
    private final User luis = s.user("Luis", "luis@correo.com");

    @Test
    void cambia_solo_su_nombre_y_sin_espacios_sobrantes() {
        assertThat(service.update(ana.id(), "  Ana Torres ").block().name()).isEqualTo("Ana Torres");
        assertThat(s.users.findById(ana.id()).block()).isEqualTo(ana.renamed("Ana Torres"));
        assertThat(s.users.findById(luis.id()).block()).isEqualTo(luis);
    }

    @Test
    void sin_nombre_o_demasiado_largo_no_se_guarda() {
        for (String bad : new String[] {null, "  ", "x".repeat(121)}) {
            assertThat(Expect.thrown(ValidationException.class, () -> service.update(ana.id(), bad).block()).getMessage()).contains("nombre");
        }
        assertThat(s.users.findById(ana.id()).block().name()).isEqualTo("Mi cuenta");
    }

    @Test
    void cambia_solo_su_color_y_empieza_en_verde() {
        assertThat(ana.accentColor()).isEqualTo(AccentColor.GREEN);
        assertThat(service.updateAppearance(ana.id(), "BLUE").block().accentColor()).isEqualTo(AccentColor.BLUE);
        assertThat(s.users.findById(ana.id()).block()).isEqualTo(ana.withAccentColor(AccentColor.BLUE));
        assertThat(s.users.findById(luis.id()).block()).isEqualTo(luis);
    }

    @Test
    void un_color_que_no_existe_no_se_guarda() {
        for (String bad : new String[] {null, "", "blue", "#1f4f8f"}) {
            assertThat(Expect.thrown(ValidationException.class, () -> service.updateAppearance(ana.id(), bad).block()).getMessage()).contains("colores");
        }
        assertThat(s.users.findById(ana.id()).block()).isEqualTo(ana);
    }

    @Test
    void quien_no_existe_no_se_cambia() {
        Expect.thrown(NotFoundException.class, () -> service.update(new UserId(UUID.randomUUID()), "Ana").block());
        Expect.thrown(NotFoundException.class, () -> service.updateAppearance(new UserId(UUID.randomUUID()), "BLUE").block());
    }
}
