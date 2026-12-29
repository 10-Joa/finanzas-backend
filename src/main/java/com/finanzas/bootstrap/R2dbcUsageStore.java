package com.finanzas.bootstrap;

import com.finanzas.shared.application.RequestLimiter;
import com.finanzas.shared.application.UsageStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Guarda en la base lo usado de los límites largos. El servidor se duerme y se reinicia a menudo. */
@Component
class R2dbcUsageStore implements UsageStore, ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(R2dbcUsageStore.class);
    /** Ningún límite que se recuerda dura más. */
    private static final Duration LONGEST = Duration.ofDays(1);

    private final Map<String, RequestLimiter> limiters = new ConcurrentHashMap<>();
    private final DatabaseClient db;
    private final Clock clock;

    R2dbcUsageStore(DatabaseClient db, Clock clock) {
        this.db = db;
        this.clock = clock;
    }

    @Override
    public void register(String name, RequestLimiter limiter) {
        if (limiters.put(name, limiter) != null) {
            throw new IllegalStateException("Dos límites con el mismo nombre: " + name);
        }
    }

    /** Las respuestas pueden llegar en otro orden: gana la ventana más nueva y, en la misma, la cuenta más alta. */
    @Override
    public void save(String name, String key, Instant start, int uses) {
        db.sql("INSERT INTO usage_counters AS c (limiter, key_hash, window_start, uses) VALUES (:name, :key, :start, :uses) "
                        + "ON CONFLICT (limiter, key_hash) DO UPDATE SET window_start = excluded.window_start, "
                        + "uses = CASE WHEN excluded.window_start > c.window_start THEN excluded.uses ELSE GREATEST(c.uses, excluded.uses) END "
                        + "WHERE excluded.window_start >= c.window_start")
                .bind("name", name).bind("key", key).bind("start", OffsetDateTime.ofInstant(start, ZoneOffset.UTC)).bind("uses", uses)
                .fetch().rowsUpdated()
                .subscribe(rows -> { }, error -> log.warn("No se pudo guardar lo usado del límite {}", name, error));
    }

    @Override
    public void run(ApplicationArguments arguments) {
        try {
            restore().block(Duration.ofSeconds(20));
        } catch (RuntimeException e) {
            log.error("No se pudo recuperar lo usado de los límites diarios: empiezan de cero", e);
        }
    }

    Mono<Void> restore() {
        return db.sql("DELETE FROM usage_counters WHERE window_start < :old")
                .bind("old", OffsetDateTime.ofInstant(clock.instant().minus(LONGEST), ZoneOffset.UTC)).fetch().rowsUpdated()
                .thenMany(db.sql("SELECT limiter, key_hash, window_start, uses FROM usage_counters").map(row -> {
                    RequestLimiter limiter = limiters.get(row.get("limiter", String.class));
                    if (limiter != null) {
                        limiter.remember(row.get("key_hash", String.class), row.get("window_start", OffsetDateTime.class).toInstant(),
                                row.get("uses", Integer.class));
                    }
                    return true;
                }).all())
                .then();
    }
}
