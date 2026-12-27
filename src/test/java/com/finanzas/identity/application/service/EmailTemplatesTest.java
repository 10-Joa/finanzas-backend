package com.finanzas.identity.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.application.port.out.SendEmailPort.EmailMessage;
import com.finanzas.identity.domain.Role;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class EmailTemplatesTest {

    private static final String LINK = "http://localhost:4200/invitations#token=abc_-1";

    @Test
    void el_enlace_va_en_el_texto_en_el_boton_y_escrito() {
        EmailMessage mail = EmailTemplates.passwordReset("ana@correo.com", LINK, Duration.ofMinutes(15));
        assertThat(mail.text()).contains("Hola:", "Vale 15 minutos", LINK + "\n");
        assertThat(mail.html()).contains("href=\"" + LINK + "\"", ">" + LINK + "</span>");
    }

    @Test
    void dice_cuanto_vale_en_minutos_o_en_horas() {
        assertThat(EmailTemplates.verification("a@b.pe", LINK, Duration.ofMinutes(30)).text()).contains("Vale 30 minutos.");
        assertThat(EmailTemplates.verification("a@b.pe", LINK, Duration.ofMinutes(90)).text()).contains("Vale 90 minutos.");
        assertThat(EmailTemplates.verification("a@b.pe", LINK, Duration.ofHours(1)).text()).contains("Vale 1 hora.");
        assertThat(EmailTemplates.verification("a@b.pe", LINK, Duration.ofHours(24)).text()).contains("Vale 24 horas.");
    }

    @Test
    void la_eliminacion_dice_el_dia_y_como_conservar_la_cuenta() {
        EmailMessage mail = EmailTemplates.accountDeletion("ana@correo.com", java.time.LocalDate.of(2026, 12, 21), "http://localhost:4200/settings");
        assertThat(mail.subject()).isEqualTo("Tu cuenta se eliminará el 21 de diciembre de 2026");
        assertThat(mail.text()).contains("Se borrará el 21 de diciembre de 2026", "http://localhost:4200/settings", "Cerramos tu sesión en todos tus dispositivos", "cambia tu contraseña");
        assertThat(mail.html()).contains(">Recuperar mi cuenta</a>");
    }

    @Test
    void quien_recibe_un_espacio_sabe_de_quien_cual_y_cuando() {
        EmailMessage mail = EmailTemplates.newOwner("beto@correo.com", "Ana", java.util.List.of("Hogar"), java.time.LocalDate.of(2027, 1, 9), LINK);
        assertThat(mail.subject()).isEqualTo("Ana te pasará «Hogar»");
        assertThat(mail.text()).contains("Será tuyo el 9 de enero de 2027", "sal del espacio antes de ese día");
    }

    @Test
    void si_la_persona_elegida_se_va_el_dueno_sabe_por_que_y_hasta_cuando() {
        EmailMessage mail = EmailTemplates.heirLeft("ana@correo.com", "Beto", DeletionNotices.LEFT, java.util.List.of("Hogar"), java.time.LocalDate.of(2027, 1, 9), false, LINK);
        assertThat(mail.text()).contains("La fecha en que se elimina tu cuenta no cambia.", "elegiste a Beto", "pero salió del espacio", "se borrará para todos el 9 de enero de 2027");
        assertThat(mail.html()).contains(">Elegir a otra persona</a>");
    }

    @Test
    void los_nombres_no_pueden_meter_html_ni_cabeceras() {
        EmailMessage mail = EmailTemplates.invitation("beto@correo.com", "<img src=x onerror='a'>", "Casa\r\nBcc: otra@correo.com 100%s", Role.VIEWER, LINK);
        assertThat(mail.html()).doesNotContain("<img").contains("&lt;img src=x onerror=&#39;a&#39;&gt;", "100%s", "Visualizador");
        assertThat(mail.subject()).doesNotContain("\r").doesNotContain("\n");
    }
}
