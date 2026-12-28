package com.finanzas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.finanzas.support.PostgresDatabase;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

/** La base se puede crear y actualizar a mano, sin el backend, y queda igual que la suya (db/README.md). */
@Testcontainers(disabledWithoutDocker = true)
class ManualDatabaseTest {

    private static final Path DB = Path.of("db");
    private static final String HELP = "¿Hay una migración nueva? Ejecuta: python db/generar.py";

    @Test
    void creada_a_mano_es_igual_que_la_del_backend_y_no_le_falta_nada() throws Exception {
        String manual = PostgresDatabase.emptyDatabase("manual_nueva");
        run(manual, DB.resolve("finanzas-schema.sql"));
        assertSameAsBackend(manual, "backend_nueva");
    }

    @Test
    void actualizada_a_mano_tambien() throws Exception {
        String manual = PostgresDatabase.emptyDatabase("manual_anterior");
        flyway(manual).target("9").load().migrate();
        for (int version = 10; change(version) != null; version++) {
            run(manual, change(version));
        }
        assertSameAsBackend(manual, "backend_anterior");
    }

    @Test
    void un_cambio_repetido_o_sin_el_anterior_no_toca_nada() throws Exception {
        String url = PostgresDatabase.emptyDatabase("manual_desorden");
        flyway(url).target("10").load().migrate();
        List<String> before = structure(url);
        assertThatThrownBy(() -> run(url, change(10))).hasMessageContaining("ya está aplicada");
        assertThatThrownBy(() -> run(url, change(12))).hasMessageContaining("falta aplicar la V11");
        assertThat(structure(url)).isEqualTo(before);
    }

    private static void assertSameAsBackend(String manual, String name) throws SQLException {
        // Comprueba también las sumas de cada migración: con una distinta el backend no arrancaría
        flyway(manual).load().validate();
        assertThat(flyway(manual).load().migrate().migrationsExecuted).as(HELP).isZero();
        String backend = PostgresDatabase.emptyDatabase(name);
        flyway(backend).load().migrate();
        assertThat(structure(manual)).as(HELP).isNotEmpty().isEqualTo(structure(backend));
    }

    private static FluentConfiguration flyway(String url) {
        return Flyway.configure().dataSource(url, null, null);
    }

    private static Path change(int version) throws IOException {
        try (var files = Files.list(DB.resolve("cambios"))) {
            return files.filter(file -> file.getFileName().toString().startsWith("V" + version + "__")).findFirst().orElse(null);
        }
    }

    private static void run(String url, Path script) throws SQLException, IOException {
        try (var connection = DriverManager.getConnection(url); var statement = connection.createStatement()) {
            statement.execute(Files.readString(script));
        }
    }

    /** Columnas, restricciones, índices, disparadores y funciones, en palabras. Sin los saltos de línea de Windows, que no cambian nada. */
    private static List<String> structure(String url) throws SQLException {
        List<String> lines = new ArrayList<>();
        try (var connection = DriverManager.getConnection(url); var statement = connection.createStatement();
             var rows = statement.executeQuery("""
                     SELECT concat_ws(' ', 'columna', table_name, ordinal_position, column_name, data_type, character_maximum_length, numeric_precision, numeric_scale, is_nullable, column_default) AS line
                       FROM information_schema.columns WHERE table_schema = 'public'
                     UNION ALL SELECT concat_ws(' ', 'restriccion', conrelid::regclass, conname, pg_get_constraintdef(oid)) FROM pg_constraint WHERE connamespace = 'public'::regnamespace
                     UNION ALL SELECT 'indice ' || indexdef FROM pg_indexes WHERE schemaname = 'public'
                     UNION ALL SELECT 'disparador ' || pg_get_triggerdef(oid) FROM pg_trigger WHERE NOT tgisinternal
                     UNION ALL SELECT 'funcion ' || pg_get_functiondef(p.oid) FROM pg_proc p WHERE pronamespace = 'public'::regnamespace AND prokind = 'f'
                       AND NOT EXISTS (SELECT 1 FROM pg_depend d WHERE d.objid = p.oid AND d.deptype = 'e')
                     ORDER BY 1""")) {
            while (rows.next()) {
                lines.add(rows.getString("line").replace("\r", ""));
            }
        }
        return lines;
    }
}
