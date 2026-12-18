package com.finanzas.ledger.adapter.in.startup;

import com.finanzas.ledger.application.port.in.SeedDefaultCategoriesUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Al arrancar, rellena las categorías iniciales de los espacios que no tengan ninguna (los creados antes de este
 * módulo). Corre en segundo plano y sin bloquear: si la base no responde solo deja un aviso en el log.
 */
@Component
class DefaultCategoriesRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DefaultCategoriesRunner.class);

    private final SeedDefaultCategoriesUseCase seed;

    DefaultCategoriesRunner(SeedDefaultCategoriesUseCase seed) {
        this.seed = seed;
    }

    @Override
    public void run(ApplicationArguments args) {
        seed.seedAllMissing().subscribe(
                count -> {
                    if (count > 0) {
                        log.info("Categorías iniciales creadas en {} espacio(s) que no tenían", count);
                    }
                },
                error -> log.warn("No se pudieron revisar las categorías iniciales al arrancar: {}", error.toString()));
    }
}
