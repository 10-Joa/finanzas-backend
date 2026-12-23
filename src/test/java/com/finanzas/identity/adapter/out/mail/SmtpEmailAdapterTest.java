package com.finanzas.identity.adapter.out.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.finanzas.identity.application.port.out.SendEmailPort.EmailMessage;
import com.finanzas.identity.application.port.out.SendEmailPort.EmailNotSentException;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;

class SmtpEmailAdapterTest {

    private static final EmailMessage MESSAGE = new EmailMessage("ana@correo.com", "Asunto con ñ", "en texto", "<p>en html</p>");

    private final Deque<MailException> failures = new ArrayDeque<>();
    private final List<MimeMessage> attempts = new ArrayList<>();
    private final SmtpEmailAdapter adapter = new SmtpEmailAdapter(new JavaMailSenderImpl() {
        @Override
        protected void doSend(MimeMessage[] messages, Object[] originals) {
            attempts.addAll(List.of(messages));
            if (!failures.isEmpty()) {
                throw failures.poll();
            }
        }
    }, "Finanzas Personales <onboarding@resend.dev>", Duration.ofMillis(1));

    private static MailSendException rejected(String reply) {
        return new MailSendException(Map.of("mensaje", new SendFailedException("Invalid Addresses", new MessagingException(reply))));
    }

    @Test
    void envia_texto_y_html_con_el_remitente_configurado() throws MessagingException, IOException {
        assertThat(adapter.send(MESSAGE).block()).isTrue();
        MimeMessage mail = attempts.get(0);
        assertThat(mail.getFrom()[0]).hasToString("Finanzas Personales <onboarding@resend.dev>");
        assertThat(mail.getSubject()).isEqualTo("Asunto con ñ");
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        mail.writeTo(raw);
        assertThat(raw.toString(StandardCharsets.UTF_8)).contains("text/plain", "en texto", "text/html", "<p>en html</p>");
    }

    @Test
    void un_fallo_pasajero_se_reintenta_con_la_misma_clave() throws MessagingException {
        failures.add(new MailSendException("sin conexión"));
        failures.add(rejected("451 4.3.0 intenta luego"));
        assertThat(adapter.send(MESSAGE).block()).isTrue();
        assertThat(attempts).hasSize(3);
        assertThat(attempts.get(2).getHeader("Resend-Idempotency-Key")).isEqualTo(attempts.get(0).getHeader("Resend-Idempotency-Key"));
        adapter.send(MESSAGE).block();
        assertThat(attempts.get(3).getHeader("Resend-Idempotency-Key")).isNotEqualTo(attempts.get(0).getHeader("Resend-Idempotency-Key"));
    }

    @Test
    void tras_dos_reintentos_devuelve_el_fallo_original() {
        for (int i = 0; i < 5; i++) {
            failures.add(new MailSendException("sin conexión"));
        }
        assertThatThrownBy(() -> adapter.send(MESSAGE).block()).isInstanceOf(EmailNotSentException.class);
        assertThat(attempts).hasSize(3);
    }

    @Test
    void un_rechazo_definitivo_o_una_clave_incorrecta_no_se_reintentan() {
        failures.add(rejected("550 5.1.1 <ana.perez@correo.com> no existe"));
        assertThatThrownBy(() -> adapter.send(MESSAGE).block()).isInstanceOf(EmailNotSentException.class)
                .hasMessageContaining("a***@correo.com").hasMessageNotContaining("perez");
        failures.add(new MailAuthenticationException("535 clave incorrecta"));
        assertThatThrownBy(() -> adapter.send(MESSAGE).block()).isInstanceOf(EmailNotSentException.class).hasMessageContaining("535");
        assertThat(attempts).hasSize(2);
    }
}
