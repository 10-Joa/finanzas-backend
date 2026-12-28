package com.finanzas.identity.adapter.out.mail;

import com.finanzas.identity.application.port.out.SendEmailPort;
import com.finanzas.shared.domain.Masks;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.mail.MailException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.util.retry.Retry;

/**
 * Envío real por SMTP (app.mail.enabled=true): Resend, Mailpit u otro, según {@code MAIL_*}. JavaMail es bloqueante: se
 * ejecuta en el scheduler de tareas bloqueantes. Reintenta los fallos pasajeros (red, respuestas 4xx); un rechazo definitivo
 * (5xx) o una clave incorrecta no se arreglan repitiendo.
 */
@Component
@ConditionalOnExpression("${app.mail.enabled:false} and '${app.mail.provider:smtp}' == 'smtp'")
class SmtpEmailAdapter implements SendEmailPort {

    private static final Logger log = LoggerFactory.getLogger(SmtpEmailAdapter.class);
    private static final int RETRIES = 2;
    private static final Duration MAX_TOTAL = Duration.ofSeconds(25);
    /** Resend descarta los repetidos con la misma clave: un reintento nunca llega dos veces. Otros servidores la ignoran. */
    private static final String IDEMPOTENCY_HEADER = "Resend-Idempotency-Key";
    private static final Pattern PERMANENT = Pattern.compile("(?m)(^|: )5\\d\\d[ -]");

    private final JavaMailSender sender;
    private final String from;
    private final Duration firstDelay;

    @Autowired
    SmtpEmailAdapter(JavaMailSender sender, @Value("${app.mail.from}") String from) {
        this(sender, from, Duration.ofSeconds(1));
    }

    SmtpEmailAdapter(JavaMailSender sender, String from, Duration firstDelay) {
        this.sender = sender;
        this.from = from;
        this.firstDelay = firstDelay;
    }

    @Override
    public Mono<Boolean> send(EmailMessage message) {
        return Mono.defer(() -> {
            String key = UUID.randomUUID().toString();
            return Mono.fromRunnable(() -> sender.send(prepare(message, key)))
                    .subscribeOn(Schedulers.boundedElastic())
                    .retryWhen(Retry.backoff(RETRIES, firstDelay).filter(SmtpEmailAdapter::isTransient)
                            .doBeforeRetry(signal -> log.warn("Correo sin enviar, se reintenta para={} causa={}",
                                    Masks.email(message.to()), signal.failure().getClass().getSimpleName()))
                            .onRetryExhaustedThrow((spec, signal) -> signal.failure()))
                    .timeout(MAX_TOTAL)
                    .onErrorMap(e -> new EmailNotSentException(e.getClass().getSimpleName() + ": " + Masks.emailsIn(e.getMessage())))
                    .then(Mono.fromCallable(() -> {
                        log.info("Correo enviado para={}", Masks.email(message.to()));
                        return true;
                    }));
        });
    }

    private MimeMessage prepare(EmailMessage message, String key) {
        MimeMessage mail = sender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(mail, true, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setTo(message.to());
            helper.setSubject(message.subject());
            helper.setText(message.text(), message.html());
            mail.setHeader(IDEMPOTENCY_HEADER, key);
            return mail;
        } catch (MessagingException e) {
            throw new MailPreparationException(e);
        }
    }

    private static boolean isTransient(Throwable error) {
        if (!(error instanceof MailSendException failure)) {
            return !(error instanceof MailException);
        }
        for (Exception cause : failure.getMessageExceptions()) {
            for (Exception e = cause; e != null; e = e instanceof MessagingException m ? m.getNextException() : null) {
                if (e.getMessage() != null && PERMANENT.matcher(e.getMessage()).find()) {
                    return false;
                }
            }
        }
        return true;
    }
}
