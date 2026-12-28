package com.finanzas.identity.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.application.port.out.SendEmailPort.EmailMessage;
import com.finanzas.identity.domain.Role;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class EmailTextsTest {

    private static final EmailTexts SPANISH = new SpanishEmails();
    private static final EmailTexts ENGLISH = new EnglishEmails();
    private static final String LINK = "http://localhost:4200/invitations#token=abc_-1";

    @Test
    void el_enlace_va_en_el_texto_en_el_boton_y_escrito() {
        EmailMessage mail = SPANISH.passwordReset("ana@correo.com", LINK, Duration.ofMinutes(15));
        assertThat(mail.text()).contains("Hola:", "Vale 15 minutos", LINK + "\n");
        assertThat(mail.html()).contains("href=\"" + LINK + "\"", ">" + LINK + "</span>");
    }

    @Test
    void dice_cuanto_vale_en_minutos_o_en_horas() {
        assertThat(SPANISH.verification("a@b.pe", LINK, Duration.ofMinutes(30)).text()).contains("Vale 30 minutos.");
        assertThat(SPANISH.verification("a@b.pe", LINK, Duration.ofMinutes(90)).text()).contains("Vale 90 minutos.");
        assertThat(SPANISH.verification("a@b.pe", LINK, Duration.ofHours(1)).text()).contains("Vale 1 hora.");
        assertThat(SPANISH.verification("a@b.pe", LINK, Duration.ofHours(24)).text()).contains("Vale 24 horas.");
    }

    @Test
    void la_eliminacion_dice_el_dia_y_como_conservar_la_cuenta() {
        EmailMessage mail = SPANISH.accountDeletion("ana@correo.com", java.time.LocalDate.of(2026, 12, 21), "http://localhost:4200/settings");
        assertThat(mail.subject()).isEqualTo("Tu cuenta se eliminará el 21 de diciembre de 2026");
        assertThat(mail.text()).contains("Se borrará el 21 de diciembre de 2026", "http://localhost:4200/settings", "Cerramos tu sesión en todos tus dispositivos", "cambia tu contraseña");
        assertThat(mail.html()).contains(">Recuperar mi cuenta</a>");
    }

    @Test
    void quien_recibe_un_espacio_sabe_de_quien_cual_y_cuando() {
        EmailMessage mail = SPANISH.newOwner("beto@correo.com", "Ana", java.util.List.of("Hogar"), java.time.LocalDate.of(2027, 1, 9), LINK);
        assertThat(mail.subject()).isEqualTo("Ana te pasará «Hogar»");
        assertThat(mail.text()).contains("Será tuyo el 9 de enero de 2027", "sal del espacio antes de ese día");
    }

    @Test
    void si_la_persona_elegida_se_va_el_dueno_sabe_por_que_y_hasta_cuando() {
        EmailMessage mail = SPANISH.heirLeft("ana@correo.com", "Beto", EmailTexts.HeirLoss.LEFT, java.util.List.of("Hogar"), java.time.LocalDate.of(2027, 1, 9), false, LINK);
        assertThat(mail.text()).contains("La fecha en que se elimina tu cuenta no cambia.", "elegiste a Beto", "pero salió del espacio", "se borrará para todos el 9 de enero de 2027");
        assertThat(mail.html()).contains(">Elegir a otra persona</a>");
    }

    @Test
    void los_nombres_no_pueden_meter_html_ni_cabeceras() {
        EmailMessage mail = SPANISH.invitation("beto@correo.com", "<img src=x onerror='a'>", "Casa\r\nBcc: otra@correo.com 100%s", Role.VIEWER, LINK);
        assertThat(mail.html()).doesNotContain("<img").contains("&lt;img src=x onerror=&#39;a&#39;&gt;", "100%s", "Visualizador");
        assertThat(mail.subject()).doesNotContain("\r").doesNotContain("\n");
    }

    @Test
    void en_ingles_todo_el_correo_va_en_ingles() {
        LocalDate day = LocalDate.of(2027, 1, 9);
        List<String> one = List.of("Home");
        List<String> many = List.of("Home", "Shop", "Trip");
        List<EmailMessage> all = new ArrayList<>(List.of(ENGLISH.passwordReset("a@b.com", LINK, Duration.ofMinutes(15)),
                ENGLISH.verification("a@b.com", LINK, Duration.ofHours(24)), ENGLISH.accountDeletion("a@b.com", day, LINK),
                ENGLISH.invitation("a@b.com", "Ana", "Home", Role.EDITOR, LINK), ENGLISH.invitation("a@b.com", "Ana", "Home", Role.VIEWER, LINK)));
        for (List<String> spaces : List.of(one, many)) {
            all.addAll(List.of(ENGLISH.ownerInvitation("a@b.com", "Ana", spaces, List.of(), null, LINK),
                    ENGLISH.ownerInvitation("a@b.com", "Ana", spaces, one, day, LINK), ENGLISH.ownerInvitation("a@b.com", "Ana", spaces, many, day, LINK),
                    ENGLISH.ownerFound("a@b.com", "Leo", spaces, null, LINK), ENGLISH.ownerFound("a@b.com", "Leo", spaces, day, LINK),
                    ENGLISH.newOwner("a@b.com", "Ana", spaces, day, LINK), ENGLISH.released("a@b.com", "Ana", true, spaces, LINK),
                    ENGLISH.released("a@b.com", "Ana", false, spaces, LINK)));
            for (EmailTexts.HeirLoss why : EmailTexts.HeirLoss.values()) {
                all.add(ENGLISH.heirLeft("a@b.com", "Leo", why, spaces, day, why == EmailTexts.HeirLoss.LEFT, LINK));
            }
        }
        for (EmailMessage mail : all) {
            assertThat(mail.subject() + mail.text() + mail.html()).doesNotContainPattern("[áéíóúñ¿¡«»]|\\b(el|los|las|un|una|de|del|para|con|tu|su|que|enlace|espacio)\\b|Personales|%s|null");
            assertThat(mail.html()).contains("<html lang=\"en\">", "If the button doesn’t work");
        }
    }

    @Test
    void el_ingles_escribe_a_su_manera_las_fechas_las_listas_y_la_duracion() {
        assertThat(ENGLISH.accountDeletion("a@b.com", LocalDate.of(2026, 12, 21), LINK).subject()).isEqualTo("Your account will be deleted on December 21, 2026");
        assertThat(ENGLISH.newOwner("a@b.com", "Ana", List.of("Home", "Shop"), LocalDate.of(2027, 1, 9), LINK).subject()).isEqualTo("Ana will transfer “Home” and “Shop” to you");
        assertThat(ENGLISH.newOwner("a@b.com", "Ana", List.of("Home", "Shop", "Trip"), LocalDate.of(2027, 1, 9), LINK).subject()).isEqualTo("Ana will transfer “Home,” “Shop,” and “Trip” to you");
        assertThat(ENGLISH.verification("a@b.com", LINK, Duration.ofHours(1)).text()).startsWith("Hi,").contains("expires in 1 hour.");
        assertThat(ENGLISH.verification("a@b.com", LINK, Duration.ofMinutes(30)).text()).contains("expires in 30 minutes.");
    }
}
