package com.finanzas.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.support.PostgresDatabase;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.connection.R2dbcTransactionManager;
import org.springframework.r2dbc.core.DatabaseClient;
import org.testcontainers.junit.jupiter.Testcontainers;
import reactor.core.publisher.Mono;

/** Varios casos de uso dentro de una transacción: se guarda todo o nada, y los eventos salen solo al confirmar la de fuera. */
@Testcontainers(disabledWithoutDocker = true)
class R2dbcTransactionRunnerTest {

    private final DatabaseClient db = PostgresDatabase.client();
    private final R2dbcTransactionRunner runner = new R2dbcTransactionRunner(new R2dbcTransactionManager(db.getConnectionFactory()));
    private final List<String> events = new ArrayList<>();
    private final UUID id = UUID.randomUUID();

    private Mono<Long> insert() {
        return runner.inTransaction(db.sql("INSERT INTO workspaces (id, name, base_currency, timezone) VALUES ('" + id
                + "', 'Hogar', 'PEN', 'America/Lima')").fetch().rowsUpdated());
    }

    private boolean saved() {
        return db.sql("SELECT 1 AS one FROM workspaces WHERE id = '" + id + "'").fetch().first().blockOptional().isPresent();
    }

    @Test
    void el_evento_espera_a_la_transaccion_de_fuera() {
        runner.inTransaction(insert().then(runner.afterCommit(() -> events.add("evento")))
                .then(Mono.fromRunnable(() -> events.add("fin de la acción")))).block();
        assertThat(events).containsExactly("fin de la acción", "evento");
        assertThat(saved()).isTrue();
    }

    @Test
    void si_falla_algo_no_queda_nada_ni_sale_el_evento() {
        Expect.thrown(IllegalStateException.class, () -> runner.inTransaction(insert()
                .then(runner.afterCommit(() -> events.add("evento")))
                .then(Mono.error(new IllegalStateException("falla el segundo paso")))).block());
        assertThat(events).isEmpty();
        assertThat(saved()).isFalse();
    }

    @Test
    void sin_transaccion_se_ejecuta_enseguida_una_vez() {
        runner.afterCommit(() -> events.add("evento")).block();
        assertThat(events).containsExactly("evento");
    }
}
