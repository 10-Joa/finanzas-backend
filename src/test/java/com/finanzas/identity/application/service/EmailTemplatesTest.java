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
    void los_nombres_no_pueden_meter_html_ni_cabeceras() {
        EmailMessage mail = EmailTemplates.invitation("beto@correo.com", "<img src=x onerror='a'>", "Casa\r\nBcc: otra@correo.com 100%s", Role.VIEWER, LINK);
        assertThat(mail.html()).doesNotContain("<img").contains("&lt;img src=x onerror=&#39;a&#39;&gt;", "100%s", "Visualizador");
        assertThat(mail.subject()).doesNotContain("\r").doesNotContain("\n");
    }
}
