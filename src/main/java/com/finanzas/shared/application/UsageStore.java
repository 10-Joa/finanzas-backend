package com.finanzas.shared.application;

import java.time.Instant;

/** Dónde se recuerda lo usado de un límite para que un reinicio no lo ponga a cero. */
public interface UsageStore {

    /** Sin memoria: para lo que puede olvidarse y para las pruebas. */
    UsageStore NONE = new UsageStore() {
        @Override
        public void register(String name, RequestLimiter limiter) {
            // Nada que recuperar
        }

        @Override
        public void save(String name, String key, Instant start, int uses) {
            // Nada que guardar
        }
    };

    /** Al arrancar se le devolverá al límite lo que llevaba usado. */
    void register(String name, RequestLimiter limiter);

    /** En segundo plano: quien pide no espera, y si falla solo se pierde esta cuenta. */
    void save(String name, String key, Instant start, int uses);
}
