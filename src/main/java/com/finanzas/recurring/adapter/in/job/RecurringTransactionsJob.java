package com.finanzas.recurring.adapter.in.job;

import com.finanzas.recurring.application.port.in.GenerateDueTransactionsUseCase;
import com.finanzas.shared.application.RequestIdContext;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Tarea programada: genera los movimientos de las reglas que ya tocan. Corre cada poco tiempo y no a una hora fija porque
 * el día empieza a horas distintas en cada espacio y porque así se pone al día sola si el servidor estuvo apagado. Cada
 * regla genera una vez al mes. Como no hay petición, cada ejecución lleva su propio requestId en los logs.
 */
@Component
@ConditionalOnProperty(name = "app.recurring.job-enabled", matchIfMissing = true)
class RecurringTransactionsJob {

    private static final Logger log = LoggerFactory.getLogger(RecurringTransactionsJob.class);
    private static final Duration MAX_DURATION = Duration.ofMinutes(10);

    private final GenerateDueTransactionsUseCase generate;

    RecurringTransactionsJob(GenerateDueTransactionsUseCase generate) {
        this.generate = generate;
    }

    /**
     * Empieza al poco de arrancar: publicado, el servidor duerme y esperar un intervalo entero dejaría los fijos sin anotar.
     * Bloquea el hilo de tareas (no uno de WebFlux): así una ejecución nunca se cruza con la siguiente.
     */
    @Scheduled(fixedDelayString = "${app.recurring.job-interval}", initialDelayString = "${app.recurring.initial-delay}")
    void run() {
        String requestId = UUID.randomUUID().toString();
        try {
            generate.generateDue().contextWrite(ctx -> ctx.put(RequestIdContext.KEY, requestId)).block(MAX_DURATION);
        } catch (RuntimeException e) {
            log.error("Falló la generación de movimientos recurrentes ejecución={}", requestId, e);
        }
    }
}
