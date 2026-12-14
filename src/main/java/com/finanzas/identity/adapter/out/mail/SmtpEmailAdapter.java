package com.finanzas.identity.adapter.out.mail;

import com.finanzas.identity.application.port.out.SendEmailPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/** Envío real por SMTP (app.mail.enabled=true). JavaMail es bloqueante: se ejecuta en el scheduler de tareas bloqueantes. */
@Component
@ConditionalOnProperty(name = "app.mail.enabled", havingValue = "true")
class SmtpEmailAdapter implements SendEmailPort {

    private final JavaMailSender sender;
    private final String from;

    SmtpEmailAdapter(JavaMailSender sender, @Value("${app.mail.from}") String from) {
        this.sender = sender;
        this.from = from;
    }

    @Override
    public Mono<Void> send(EmailMessage message) {
        return Mono.<Void>fromRunnable(() -> {
            SimpleMailMessage mail = new SimpleMailMessage();
            mail.setFrom(from);
            mail.setTo(message.to());
            mail.setSubject(message.subject());
            mail.setText(message.body());
            sender.send(mail);
        }).subscribeOn(Schedulers.boundedElastic());
    }
}
