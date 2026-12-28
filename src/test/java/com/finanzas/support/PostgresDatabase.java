package com.finanzas.support;

import io.r2dbc.spi.ConnectionFactories;
import io.r2dbc.spi.ConnectionFactoryOptions;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.r2dbc.core.DatabaseClient;
import org.testcontainers.containers.Container;
import org.testcontainers.containers.ExecConfig;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * PostgreSQL real en Docker con las migraciones de Flyway, para probar los repositorios R2DBC. Es un solo
 * contenedor para todas las pruebas (Testcontainers lo elimina al terminar); cada prueba crea su propio espacio.
 * La clase de prueba debe llevar {@code @Testcontainers(disabledWithoutDocker = true)}.
 */
public final class PostgresDatabase {

    private static PostgreSQLContainer container;
    private static DatabaseClient client;

    private PostgresDatabase() {
    }

    public static synchronized DatabaseClient client() {
        if (client == null) {
            container = new PostgreSQLContainer("postgres:17");
            container.start();
            Flyway.configure().dataSource(container.getJdbcUrl(), container.getUsername(), container.getPassword()).load().migrate();
            client = DatabaseClient.create(ConnectionFactories.get(ConnectionFactoryOptions.builder()
                    .option(ConnectionFactoryOptions.DRIVER, "postgresql")
                    .option(ConnectionFactoryOptions.HOST, container.getHost())
                    .option(ConnectionFactoryOptions.PORT, container.getFirstMappedPort())
                    .option(ConnectionFactoryOptions.USER, container.getUsername())
                    .option(ConnectionFactoryOptions.PASSWORD, container.getPassword())
                    .option(ConnectionFactoryOptions.DATABASE, container.getDatabaseName())
                    .build()));
        }
        return client;
    }

    /** Una base vacía en el mismo contenedor, para probar una migración con datos anteriores a ella. */
    public static synchronized String emptyDatabase(String name) throws SQLException {
        client();
        try (var connection = DriverManager.getConnection(container.getJdbcUrl(), container.getUsername(), container.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE " + name);
        }
        return container.getJdbcUrl().replaceFirst("/" + container.getDatabaseName() + "\\b", "/" + name)
                + (container.getJdbcUrl().contains("?") ? "&" : "?") + "user=" + container.getUsername() + "&password=" + container.getPassword();
    }

    /** Para conectarse por fuera de la aplicación. */
    public static synchronized String jdbcUrl() {
        client();
        return container.getJdbcUrl() + (container.getJdbcUrl().contains("?") ? "&" : "?") + "user=" + container.getUsername() + "&password=" + container.getPassword();
    }

    /** Ejecuta un script con psql, como lo haría una persona, y devuelve lo que escribió. */
    public static synchronized Container.ExecResult psql(String database, Path script, Map<String, String> env) throws Exception {
        client();
        container.copyFileToContainer(MountableFile.forHostPath(script), "/var/tmp/script.sql");
        return container.execInContainer(ExecConfig.builder().envVars(env)
                .command(new String[] {"psql", "-U", container.getUsername(), "-d", database, "-f", "/var/tmp/script.sql"}).build());
    }

    /** Para las pruebas que arrancan la aplicación entera: usan este contenedor, nunca la base de desarrollo. */
    public static void configure(DynamicPropertyRegistry registry) {
        client();
        registry.add("spring.r2dbc.url", () -> container.getJdbcUrl().replaceFirst("^jdbc:", "r2dbc:"));
        registry.add("spring.r2dbc.username", container::getUsername);
        registry.add("spring.r2dbc.password", container::getPassword);
        registry.add("spring.flyway.url", container::getJdbcUrl);
        registry.add("spring.flyway.user", container::getUsername);
        registry.add("spring.flyway.password", container::getPassword);
    }
}
