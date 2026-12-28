package com.finanzas.identity.application.service;

import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.shared.application.RequestLimiter;
import java.time.Clock;
import java.time.Duration;

/** Correos al día que puede provocar una persona y que puede recibir una dirección: que nadie llene el buzón de otro. */
final class SendingLimits {

    static final int MAX_PER_SENDER = 20;
    static final int MAX_PER_RECIPIENT = 3;

    private final RequestLimiter perSender;
    private final RequestLimiter perRecipient;

    SendingLimits(Clock clock) {
        this.perSender = new RequestLimiter(clock, MAX_PER_SENDER, Duration.ofDays(1));
        this.perRecipient = new RequestLimiter(clock, MAX_PER_RECIPIENT, Duration.ofDays(1));
    }

    boolean allow(String sender, EmailAddress to) {
        return perSender.use(sender).isEmpty() && perRecipient.use(to.value()).isEmpty();
    }
}
