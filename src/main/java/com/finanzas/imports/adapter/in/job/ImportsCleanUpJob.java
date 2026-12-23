package com.finanzas.imports.adapter.in.job;

import com.finanzas.imports.application.port.in.CleanUpImportsUseCase;
import com.finanzas.shared.application.RequestIdContext;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Tarea programada: borra los archivos que nadie confirmó. Como no hay petición, cada ejecución lleva su propio requestId en los logs. */
@Component
@ConditionalOnProperty(name = "app.cleanup.job-enabled", matchIfMissing = true)
class ImportsCleanUpJob {

    private static final Logger log = LoggerFactory.getLogger(ImportsCleanUpJob.class);
    private static final Duration MAX_DURATION = Duration.ofMinutes(10);

    private final CleanUpImportsUseCase imports;

    ImportsCleanUpJob(CleanUpImportsUseCase imports) {
        this.imports = imports;
    }

    @Scheduled(fixedDelayString = "${app.cleanup.job-interval}", initialDelayString = "1m")
    void run() {
        String requestId = UUID.randomUUID().toString();
        try {
            Long deleted = imports.cleanUp().contextWrite(ctx -> ctx.put(RequestIdContext.KEY, requestId)).block(MAX_DURATION);
            log.info("Limpieza terminada borrados={} ejecución={}", deleted, requestId);
        } catch (RuntimeException e) {
            log.error("Falló la limpieza ejecución={}", requestId, e);
        }
    }
}
