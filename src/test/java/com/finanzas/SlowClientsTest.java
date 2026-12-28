package com.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.support.PostgresDatabase;
import java.io.IOException;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Con solo dos conexiones a la base, quien descarga sin leer no puede dejar a los demás sin servicio. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {"app.recurring.job-enabled=false",
        "app.cleanup.job-enabled=false", "app.account-deletion.job-enabled=false", "app.mail.enabled=false", "app.identity.email-verification=false",
        "app.rate-limit.max-registrations=1000", "spring.r2dbc.pool.initial-size=1", "spring.r2dbc.pool.max-size=2", "spring.r2dbc.pool.max-acquire-time=2s"})
class SlowClientsTest {

    @LocalServerPort
    private int port;

    private final DatabaseClient db = PostgresDatabase.client();
    private final HttpClient http = HttpClient.newHttpClient();

    private record Person(String token, String space) {
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresDatabase.configure(registry);
    }

    private HttpResponse<String> send(HttpRequest.Builder request, String path) throws Exception {
        return http.send(request.uri(URI.create("http://localhost:" + port + "/api/v1" + path)).timeout(Duration.ofSeconds(10)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    /** Con 20 MB de movimientos: más de lo que cabe en la red sin que nadie lea. */
    private Person personWithData() throws Exception {
        String email = UUID.randomUUID() + "@correo.com";
        String answer = send(HttpRequest.newBuilder().header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(
                "{\"name\":\"Ana\",\"email\":\"" + email + "\",\"password\":\"MiClave2026\"}")), "/auth/register").body();
        String space = db.sql("SELECT m.workspace_id AS id FROM memberships m JOIN users u ON u.id = m.user_id WHERE u.email = :email").bind("email", email)
                .map(row -> row.get("id", UUID.class)).one().block().toString();
        UUID account = UUID.randomUUID();
        db.sql("INSERT INTO accounts (id, workspace_id, name, type, currency) VALUES ('" + account + "', '" + space + "', 'Caja', 'CASH', 'PEN')").then().block();
        db.sql("INSERT INTO categories (id, workspace_id, name, kind) VALUES ('" + account + "', '" + space + "', 'Comida nueva', 'EXPENSE')").then().block();
        db.sql("INSERT INTO transactions (workspace_id, date, type, status, amount, account_id, category_id, note, created_by) SELECT '" + space
                + "', '2026-12-01', 'EXPENSE', 'POSTED', 1, '" + account + "', '" + account + "', repeat('x', 490), (SELECT id FROM users WHERE email = '" + email
                + "') FROM generate_series(1, 40000)").then().block();
        return new Person(answer.replaceAll(".*\"accessToken\":\"([^\"]+).*", "$1"), space);
    }

    /** Pide el archivo, espera a que empiece y no lee más. */
    private Socket stalled(Person who) throws IOException {
        Socket socket = new Socket();
        socket.setReceiveBufferSize(4096);
        socket.connect(new java.net.InetSocketAddress("localhost", port));
        socket.setSoTimeout(20_000);
        socket.getOutputStream().write(("GET /api/v1/reports/export.csv?from=2026-12-01&to=2026-12-31 HTTP/1.1\r\nHost: localhost\r\nAuthorization: Bearer " + who.token()
                + "\r\nX-Workspace-Id: " + who.space() + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        assertThat(new String(socket.getInputStream().readNBytes(12), StandardCharsets.US_ASCII)).isEqualTo("HTTP/1.1 200");
        return socket;
    }

    @Test
    void dos_descargas_que_nadie_lee_no_bloquean_a_los_demas() throws Exception {
        List<Person> people = List.of(personWithData(), personWithData());
        List<Socket> sockets = new ArrayList<>();
        try {
            for (Person who : people) {
                sockets.add(stalled(who));
            }
            for (int i = 0; i < 5; i++) {
                assertThat(send(HttpRequest.newBuilder().header("Authorization", "Bearer " + people.getFirst().token()).GET(), "/me").statusCode()).isEqualTo(200);
            }
        } finally {
            for (Socket socket : sockets) {
                socket.close();
            }
        }
    }

    @Test
    void sin_conexiones_libres_responde_503_y_no_espera_sin_fin() throws Exception {
        Person ana = personWithData();
        // Alguien bloquea la tabla que mira cada petición: las dos conexiones quedan esperando
        try (var connection = java.sql.DriverManager.getConnection(PostgresDatabase.jdbcUrl())) {
            connection.setAutoCommit(false);
            connection.createStatement().execute("LOCK TABLE refresh_tokens IN ACCESS EXCLUSIVE MODE");
            var pending = List.of(1, 2, 3, 4).stream().map(i -> http.sendAsync(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/me"))
                    .header("Authorization", "Bearer " + ana.token()).build(), HttpResponse.BodyHandlers.ofString())).toList();
            HttpResponse<String> answer = (HttpResponse<String>) java.util.concurrent.CompletableFuture.anyOf(pending.toArray(java.util.concurrent.CompletableFuture[]::new))
                    .get(10, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(answer.statusCode()).isEqualTo(503);
            assertThat(answer.body()).contains("SERVICE_BUSY");
            assertThat(answer.headers().firstValue("Retry-After")).isPresent();
            connection.rollback();
        }
    }
}
