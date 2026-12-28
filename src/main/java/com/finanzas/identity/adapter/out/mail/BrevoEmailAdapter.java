package com.finanzas.identity.adapter.out.mail;

import com.finanzas.identity.application.port.out.SendEmailPort;
import com.finanzas.shared.domain.Masks;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

/**
 * Envío por la API web de Brevo ({@code MAIL_PROVIDER=brevo}), para los servidores que no dejan salir correo por SMTP, como el
 * plan gratis de Render. Reintenta solo lo pasajero. Todos los intentos llevan la misma clave, para no enviarlo dos veces.
 */
@Component
@ConditionalOnExpression("${app.mail.enabled:false} and '${app.mail.provider:smtp}' == 'brevo'")
class BrevoEmailAdapter implements SendEmailPort {

    private static final Logger log = LoggerFactory.getLogger(BrevoEmailAdapter.class);
    private static final int RETRIES = 2;
    private static final Duration PER_ATTEMPT = Duration.ofSeconds(10);
    private static final Duration MAX_TOTAL = Duration.ofSeconds(25);

    private final WebClient client;
    private final Map<String, String> from;
    private final Duration firstDelay;

    @Autowired
    BrevoEmailAdapter(@Value("${app.mail.api-url}") String url, @Value("${app.mail.api-key}") String key, @Value("${app.mail.from}") String from) {
        this(url, key, from, Duration.ofSeconds(1));
    }

    BrevoEmailAdapter(String url, String key, String from, Duration firstDelay) {
        if (key.isBlank()) {
            throw new IllegalStateException("Falta MAIL_API_KEY, la clave de la API de Brevo");
        }
        this.client = WebClient.builder().baseUrl(url).defaultHeader("api-key", key).build();
        this.from = sender(from);
        this.firstDelay = firstDelay;
    }

    /** De {@code Nombre <correo>}, como en SMTP. */
    private static Map<String, String> sender(String from) {
        try {
            InternetAddress address = new InternetAddress(from);
            return address.getPersonal() == null ? Map.of("email", address.getAddress())
                    : Map.of("name", address.getPersonal(), "email", address.getAddress());
        } catch (AddressException e) {
            throw new IllegalStateException("MAIL_FROM no es una dirección válida", e);
        }
    }

    @Override
    public Mono<Boolean> send(EmailMessage message) {
        return Mono.defer(() -> {
            Map<String, Object> body = Map.of("sender", from, "to", List.of(Map.of("email", message.to())), "subject", message.subject(),
                    "textContent", message.text(), "htmlContent", message.html(),
                    "headers", Map.of("idempotencyKey", UUID.randomUUID().toString()));
            return client.post().uri("/v3/smtp/email").bodyValue(body)
                    .exchangeToMono(response -> response.releaseBody()
                            .then(response.statusCode().is2xxSuccessful() ? Mono.just(true) : Mono.error(new Rejected(response.statusCode()))))
                    .timeout(PER_ATTEMPT)
                    .retryWhen(Retry.backoff(RETRIES, firstDelay).filter(BrevoEmailAdapter::isTransient)
                            .doBeforeRetry(signal -> log.warn("Correo sin enviar, se reintenta para={} causa={}", Masks.email(message.to()),
                                    reason(signal.failure())))
                            .onRetryExhaustedThrow((spec, signal) -> signal.failure()))
                    .timeout(MAX_TOTAL)
                    .onErrorMap(e -> new EmailNotSentException(reason(e)))
                    .doOnNext(sent -> log.info("Correo enviado para={}", Masks.email(message.to())));
        });
    }

    private static boolean isTransient(Throwable error) {
        return error instanceof Rejected rejected ? rejected.status.is5xxServerError() || rejected.status.value() == 429
                : error instanceof WebClientRequestException || error instanceof IOException || error instanceof TimeoutException;
    }

    /** Sin el cuerpo de la respuesta: puede repetir la dirección. */
    private static String reason(Throwable error) {
        return error instanceof Rejected rejected ? "HTTP " + rejected.status.value() : error.getClass().getSimpleName();
    }

    private static final class Rejected extends RuntimeException {
        private final transient HttpStatusCode status;

        Rejected(HttpStatusCode status) {
            super(null, null, false, false);
            this.status = status;
        }
    }
}
