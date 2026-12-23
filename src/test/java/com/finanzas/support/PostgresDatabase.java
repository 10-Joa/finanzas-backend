package com.finanzas.support;

import io.r2dbc.spi.ConnectionFactories;
import io.r2dbc.spi.ConnectionFactoryOptions;
import org.springframework.r2dbc.core.DatabaseClient;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * PostgreSQL real en Docker con {@code db/finanzas-schema.sql}, para probar los repositorios R2DBC. Es un solo
 * contenedor para todas las pruebas (Testcontainers lo elimina al terminar); cada prueba crea su propio espacio.
 * La clase de prueba debe llevar {@code @Testcontainers(disabledWithoutDocker = true)}.
 */
public final class PostgresDatabase {

    private static DatabaseClient client;

    private PostgresDatabase() {
    }

    public static synchronized DatabaseClient client() {
        if (client == null) {
            PostgreSQLContainer container = new PostgreSQLContainer("postgres:17")
                    .withCopyFileToContainer(MountableFile.forHostPath("db/finanzas-schema.sql"),
                            "/docker-entrypoint-initdb.d/schema.sql");
            container.start();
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
}
