package com.finanzas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.finanzas.support.PostgresDatabase;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

/** db/usuarios.sql: el usuario del API trabaja con los datos y no puede tocar las tablas. */
@Testcontainers(disabledWithoutDocker = true)
class DatabaseUsersTest {

    private static final Path SCRIPT = Path.of("db", "usuarios.sql");

    @Test
    void el_api_lee_y_escribe_pero_no_cambia_las_tablas_ni_las_futuras() throws Exception {
        String url = PostgresDatabase.emptyDatabase("usuarios");
        Map<String, String> env = Map.of("DB_USER", "finanzas_api", "DB_PASSWORD", "con 'comilla'");
        // Antes de la primera migración, como en una base recién creada, y otra vez después
        assertThat(PostgresDatabase.psql("usuarios", SCRIPT, env).getExitCode()).isZero();
        Flyway.configure().dataSource(url, null, null).load().migrate();
        assertThat(PostgresDatabase.psql("usuarios", SCRIPT, env).getExitCode()).isZero();

        try (Connection api = DriverManager.getConnection(url.replaceAll("[?&]user=.*", ""), "finanzas_api", "con 'comilla'");
             var statement = api.createStatement()) {
            assertThat(statement.executeUpdate("UPDATE users SET email = email")).isZero();
            assertThat(statement.executeUpdate("DELETE FROM transactions")).isZero();
            for (String forbidden : new String[] {"DROP TABLE users", "ALTER TABLE users ADD COLUMN x int", "CREATE TABLE x (id int)", "TRUNCATE users",
                "SELECT * FROM flyway_schema_history"}) {
                assertThatThrownBy(() -> statement.execute(forbidden)).as(forbidden).hasMessageMatching("(?s).*(must be owner|permission denied).*");
            }
        }
    }

    @Test
    void sin_contrasena_no_crea_nada() throws Exception {
        PostgresDatabase.emptyDatabase("usuarios_sin_clave");
        var result = PostgresDatabase.psql("usuarios_sin_clave", SCRIPT, Map.of("DB_USER", "sin_clave"));
        assertThat(result.getExitCode()).isNotZero();
        assertThat(result.getStderr()).contains("Falta DB_PASSWORD");
    }
}
