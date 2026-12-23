package com.finanzas.identity.support;

import com.finanzas.identity.application.port.out.SendEmailPort;
import java.util.ArrayList;
import java.util.List;
import reactor.core.publisher.Mono;

/** Guarda los correos "enviados" para poder revisarlos. */
public class RecordingEmailPort implements SendEmailPort {

    private final List<EmailMessage> sent = new ArrayList<>();

    public List<EmailMessage> sent() {
        return sent;
    }

    @Override
    public Mono<Boolean> send(EmailMessage message) {
        sent.add(message);
        return Mono.just(true);
    }
}
