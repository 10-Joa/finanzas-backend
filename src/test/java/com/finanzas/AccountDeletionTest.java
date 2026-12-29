package com.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.application.port.in.DeleteWorkspaceUseCase;
import com.finanzas.identity.application.port.in.EraseDueAccountsUseCase;
import com.finanzas.identity.application.port.out.AccountDeletionRepository;
import com.finanzas.identity.application.port.out.OpaqueTokens;
import com.finanzas.identity.domain.PromisedSpace;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.PostgresDatabase;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.junit.jupiter.Testcontainers;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/** Eliminar la cuenta, o un espacio, de principio a fin, por HTTP y con PostgreSQL: es irreversible, así que se mira tabla por tabla. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {"app.recurring.job-enabled=false",
        "app.cleanup.job-enabled=false", "app.account-deletion.job-enabled=false", "app.mail.enabled=false",
        "app.identity.email-verification=false", "app.rate-limit.max-registrations=1000",
        "app.rate-limit.max-requests=1000"})
class AccountDeletionTest {

    private static final String PASSWORD = "MiClave2026";

    /** Alguien con su sesión y el espacio que nace con su cuenta. */
    private record Person(String id, String email, String token, String space) {
    }

    @LocalServerPort
    private int port;
    @Autowired
    private EraseDueAccountsUseCase accounts;
    @Autowired
    private DeleteWorkspaceUseCase workspaces;
    @Autowired
    private AccountDeletionRepository deletions;
    @Autowired
    private OpaqueTokens tokens;

    private final DatabaseClient db = PostgresDatabase.client();
    /** Pedir la baja cierra las sesiones: aquí queda la que se abre después. */
    private final Map<String, String> sessions = new HashMap<>();
    private Person ana;
    private Person beto;
    private Person carla;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresDatabase.configure(registry);
    }

    @BeforeEach
    void people() {
        ana = register("Ana Torres");
        beto = register("Beto");
        carla = register("Carla");
    }

    private WebTestClient.ResponseSpec call(Person who, String space, HttpMethod method, String path, Object body) {
        var request = WebTestClient.bindToServer().baseUrl("http://localhost:" + port + "/api/v1").build()
                .method(method).uri(path).contentType(MediaType.APPLICATION_JSON);
        if (who != null) {
            request.header("Authorization", "Bearer " + sessions.getOrDefault(who.email(), who.token()));
        }
        if (space != null) {
            request.header("X-Workspace-Id", space);
        }
        return body == null ? request.exchange() : request.bodyValue(body).exchange();
    }

    private Map<String, Object> send(Person who, String space, HttpMethod method, String path, Object body) {
        return call(who, space, method, path, body).expectStatus().is2xxSuccessful()
                .expectBody(new ParameterizedTypeReference<Map<String, Object>>() { }).returnResult().getResponseBody();
    }

    private String post(Person who, String space, String path, Map<String, Object> body) {
        return (String) send(who, space, HttpMethod.POST, path, body).get("id");
    }

    private List<Map<String, Object>> list(Person who, String path) {
        return call(who, null, HttpMethod.GET, path, null).expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<List<Map<String, Object>>>() { }).returnResult().getResponseBody();
    }

    private Person register(String name) {
        String email = UUID.randomUUID() + "@correo.com";
        String token = (String) send(null, null, HttpMethod.POST, "/auth/register", Map.of("name", name, "email", email, "password", PASSWORD))
                .get("accessToken");
        Person person = new Person(null, email, token, null);
        return new Person((String) send(person, null, HttpMethod.GET, "/me", null).get("id"), email, token,
                (String) list(person, "/workspaces").getFirst().get("id"));
    }

    private String shared(Person owner, String name, Map<Person, String> members) {
        String space = post(owner, null, "/workspaces", Map.of("name", name, "baseCurrency", "PEN", "timezone", "America/Lima"));
        members.forEach((person, role) -> join(space, person, role));
        return space;
    }

    private void join(String space, Person person, String role) {
        sql("INSERT INTO memberships (user_id, workspace_id, role) VALUES ('" + person.id() + "', '" + space + "', '" + role + "')");
    }

    private void sql(String statement) {
        db.sql(statement).fetch().rowsUpdated().block();
    }

    private long count(String table, String where) {
        return db.sql("SELECT count(*) AS n FROM " + table + " WHERE " + where).map((row, metadata) -> row.get("n", Long.class)).one().block();
    }

    /** Un espacio con algo en cada tabla. */
    private void fill(Person who, String space) {
        String cash = post(who, space, "/accounts", Map.of("name", "Efectivo", "type", "CASH", "currency", "PEN", "openingBalance", 1000));
        String card = post(who, space, "/accounts", Map.of("name", "Visa", "type", "CREDIT_CARD", "currency", "PEN", "closingDay", 10, "dueDay", 25));
        String type = post(who, space, "/account-types", Map.of("name", "Caja"));
        post(who, space, "/accounts", Map.of("name", "Chica", "type", "CUSTOM", "customTypeId", type, "currency", "PEN"));
        String parent = post(who, space, "/categories", Map.of("name", "Casa", "kind", "EXPENSE"));
        String food = post(who, space, "/categories", Map.of("name", "Comida", "kind", "EXPENSE", "parentId", parent));
        send(who, space, HttpMethod.PUT, "/accounts/" + card + "/statements/2026-01",
                Map.of("closingDate", "2026-01-10", "dueDate", "2026-01-25", "statementAmount", 90));
        String transaction = post(who, space, "/transactions",
                Map.of("type", "EXPENSE", "date", "2026-01-10", "amount", 20, "accountId", cash, "categoryId", food));
        post(who, space, "/budgets", Map.of("categoryId", food, "month", "2026-01", "limitAmount", 300));
        post(who, space, "/recurring-rules", Map.of("name", "Luz", "type", "EXPENSE", "amount", 50, "accountId", cash, "categoryId", food,
                "dayOfMonth", 5, "startDate", "2026-01-01"));
        send(who, space, HttpMethod.POST, "/installment-plans", Map.of("cardAccountId", card, "description", "Tele", "principalAmount", 300,
                "installmentsCount", 3, "firstDueDate", "2026-02-25", "registerPurchase", true, "purchaseDate", "2026-01-12",
                "categoryId", food));
        String project = post(who, space, "/projects", Map.of("name", "Baño"));
        String area = post(who, space, "/projects/" + project + "/areas", Map.of("name", "Ducha"));
        post(who, space, "/projects/" + project + "/items", Map.of("name", "Piso", "areaId", area, "budgetAmount", 500));
        String goal = post(who, space, "/savings/goals", Map.of("name", "Viaje", "status", "ACTIVE", "currency", "PEN", "targetAmount", 900));
        post(who, space, "/savings/goals/" + goal + "/items", Map.of("name", "Pasajes", "amount", 900));
        post(who, space, "/savings/goals/" + goal + "/places", Map.of("name", "Cusco"));
        send(who, space, HttpMethod.POST, "/savings/goals/" + goal + "/contributions", Map.of("amount", 10, "date", "2026-01-11"));
        UUID asset = UUID.randomUUID();
        sql("INSERT INTO assets (id, workspace_id, kind, mime, size_bytes) VALUES ('" + asset + "', '" + space + "', 'GOAL_COVER', 'image/png', 1)");
        sql("INSERT INTO asset_contents (asset_id, workspace_id, content) VALUES ('" + asset + "', '" + space + "', 'x')");
        sql("UPDATE savings_goals SET cover_asset_id = '" + asset + "' WHERE id = '" + goal + "'");
        UUID batch = UUID.randomUUID();
        sql("INSERT INTO import_batches (id, workspace_id, file_name, created_by) VALUES ('" + batch + "', '" + space + "', 'a.csv', '" + who.id() + "')");
        sql("INSERT INTO import_rows (workspace_id, batch_id, raw_data, row_index, transaction_id) VALUES ('" + space + "', '" + batch + "', '{}', 1, '"
                + transaction + "')");
        sql("INSERT INTO exchange_rates (workspace_id, from_currency, to_currency, date, rate, source) VALUES ('" + space
                + "', 'USD', 'PEN', '2026-01-01', 3.7, 'MANUAL')");
        sql("INSERT INTO invitations (workspace_id, email, role, token_hash, expires_at, invited_by) VALUES ('" + space
                + "', 'alguien@correo.com', 'VIEWER', '" + UUID.randomUUID() + "', now() + interval '7 days', '" + who.id() + "')");
    }

    /** Filas de ese espacio en cada tabla que guarda datos de espacios, tomadas del esquema: una tabla nueva entra sola. */
    private Map<String, Long> rowsOf(String space) {
        Map<String, Long> rows = new TreeMap<>();
        for (String table : db.sql("SELECT c.table_name AS name FROM information_schema.columns c JOIN information_schema.tables t "
                        + "ON t.table_name = c.table_name AND t.table_schema = c.table_schema WHERE c.table_schema = 'public' "
                        + "AND c.column_name = 'workspace_id' AND t.table_type = 'BASE TABLE'")
                .map((row, metadata) -> row.get("name", String.class)).all().collectList().block()) {
            rows.put(table, count(table, "workspace_id = '" + space + "'"));
        }
        return rows;
    }

    private Map<String, Object> request(Person who, List<Map<String, Object>> spaces) {
        Map<String, Object> user = send(who, null, HttpMethod.POST, "/me/deletion", Map.of("password", PASSWORD, "spaces", spaces));
        login(who);
        return user;
    }

    private void login(Person who) {
        sessions.put(who.email(), (String) send(null, null, HttpMethod.POST, "/auth/login", Map.of("email", who.email(), "password", PASSWORD))
                .get("accessToken"));
    }

    private static Map<String, Object> transfer(String space, Person heir) {
        return Map.of("workspaceId", space, "action", "TRANSFER", "newOwnerId", heir.id());
    }

    private static Map<String, Object> delete(String space) {
        return Map.of("workspaceId", space, "action", "DELETE");
    }

    private void letTimePass(Person who) {
        sql("UPDATE users SET deletion_at = now() - interval '1 second' WHERE id = '" + who.id() + "' AND deletion_at IS NOT NULL");
        accounts.eraseDue().block();
    }

    private Map<String, String> roles(Person who, String space) {
        Map<String, String> roles = new HashMap<>();
        list(who, "/workspaces/" + space + "/members").forEach(m -> roles.put((String) m.get("name"), (String) m.get("role")));
        return roles;
    }

    @Test
    void pasado_el_plazo_se_borra_lo_suyo_y_lo_de_los_demas_se_queda() {
        fill(ana, ana.space());
        assertThat(rowsOf(ana.space())).as("la prueba llena todas las tablas").allSatisfy((table, rows) -> {
            if (!table.equals("account_deletion_spaces")) {
                assertThat(rows).as(table).isPositive();
            }
        });
        String home = shared(ana, "Hogar", Map.of(beto, "VIEWER", carla, "EDITOR"));
        String shop = shared(ana, "Tienda", Map.of(beto, "EDITOR"));
        String others = shared(beto, "De Beto", Map.of(ana, "EDITOR"));
        fill(ana, home);
        String account = post(ana, others, "/accounts", Map.of("name", "Banco", "type", "SAVINGS", "currency", "PEN"));
        sql("INSERT INTO invitations (workspace_id, email, role, token_hash, expires_at, invited_by) VALUES ('" + carla.space() + "', '"
                + ana.email() + "', 'VIEWER', '" + UUID.randomUUID() + "', now() + interval '7 days', '" + carla.id() + "')");
        Map<String, Long> homeBefore = rowsOf(home);

        assertThat(request(ana, List.of(transfer(home, beto), delete(shop)))).containsKey("deletionAt");
        // Hasta ese día todo sigue igual, y los demás solo se enteran del espacio que se va a borrar
        accounts.eraseDue().block();
        assertThat(roles(ana, home)).containsEntry("Ana Torres", "OWNER");
        assertThat(list(beto, "/workspaces")).filteredOn(w -> w.containsKey("deletionAt")).extracting(w -> w.get("name")).containsExactly("Tienda");

        letTimePass(ana);

        assertThat(rowsOf(ana.space()).values()).containsOnly(0L);
        assertThat(rowsOf(shop).values()).containsOnly(0L);
        assertThat(count("workspaces", "id IN ('" + ana.space() + "', '" + shop + "')")).isZero();
        assertThat(roles(beto, home)).isEqualTo(Map.of("Beto", "OWNER", "Carla", "EDITOR"));
        Map<String, Long> homeAfter = rowsOf(home);
        for (Map<String, Long> rows : List.of(homeBefore, homeAfter)) {
            rows.keySet().removeAll(List.of("memberships", "audit_log", "account_deletion_spaces"));
        }
        assertThat(homeAfter).as("el espacio que pasa a Beto no pierde nada").isEqualTo(homeBefore);
        assertThat(count("invitations", "workspace_id = '" + home + "' AND revoked_at IS NULL")).isZero();
        assertThat(roles(beto, others)).isEqualTo(Map.of("Beto", "OWNER"));
        assertThat(count("accounts", "id = '" + account + "'")).isOne();

        // Nada permite saber quién era ni entrar con su cuenta
        for (String table : List.of("refresh_tokens", "memberships", "password_reset_tokens", "email_verification_tokens", "account_deletion_spaces")) {
            assertThat(count(table, "user_id = '" + ana.id() + "'")).as(table).isZero();
        }
        assertThat(count("users", "to_jsonb(users)::text LIKE '%Ana Torres%' AND id = '" + ana.id() + "'")).isZero();
        assertThat(count("users", "email = '" + ana.email() + "'") + count("invitations", "email = '" + ana.email() + "'")).isZero();
        assertThat(count("audit_log", "changes::text LIKE '%Ana Torres%' AND entity_id = '" + ana.id() + "'")).isZero();
        call(ana, null, HttpMethod.GET, "/me", null).expectStatus().isUnauthorized();
        call(null, null, HttpMethod.POST, "/auth/login", Map.of("email", ana.email(), "password", PASSWORD)).expectStatus().isUnauthorized();

        // El historial conserva lo que hizo, a nombre de un usuario eliminado
        List<Map<String, Object>> history = entries(beto, others);
        assertThat(history).filteredOn(e -> "account".equals(e.get("entity"))).singleElement()
                .satisfies(e -> assertThat((String) e.get("userName")).matches("Usuario eliminado \\d{8}"));
        assertThat(history).filteredOn(e -> "member".equals(e.get("entity"))).singleElement()
                .satisfies(e -> assertThat(e.get("changes").toString()).contains("Usuario eliminado", "EDITOR"));
        assertThat(entries(beto, home)).filteredOn(e -> "member".equals(e.get("entity"))).extracting(e -> e.get("action"))
                .containsExactlyInAnyOrder("UPDATE", "DELETE");

        // Su correo queda libre
        send(null, null, HttpMethod.POST, "/auth/register", Map.of("name", "Ana", "email", ana.email(), "password", PASSWORD));
    }

    /** El historial se escribe después de confirmar: se espera a que llegue. */
    private List<Map<String, Object>> entries(Person who, String space) {
        List<Map<String, Object>> found = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            found = items(send(who, space, HttpMethod.GET, "/audit-log?limit=100", null));
            if (found.stream().anyMatch(e -> "member".equals(e.get("entity")) && "DELETE".equals(e.get("action")))) {
                break;
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
        return found;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> items(Map<String, Object> page) {
        return (List<Map<String, Object>>) page.values().stream().filter(List.class::isInstance).findFirst().orElseThrow();
    }

    @Test
    void al_pedirla_se_cierran_sus_sesiones_y_solo_vuelve_para_recuperarla() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR"));
        String before = ana.token();
        send(ana, null, HttpMethod.POST, "/me/deletion", Map.of("password", PASSWORD, "spaces", List.of(delete(home))));
        call(ana, null, HttpMethod.GET, "/me", null).expectStatus().isUnauthorized();
        // Lo que puede pedir quien se va también exige sesión
        for (String path : List.of("/me", "/workspaces", "/workspaces/" + home + "/members", "/reports/export.csv")) {
            refused(call(null, null, HttpMethod.GET, path, null), 401, "AUTH_TOKEN_INVALID");
        }
        login(ana);
        assertThat(sessions.get(ana.email())).isNotEqualTo(before);

        // Lo que necesita para decidir y llevarse lo suyo
        assertThat(send(ana, null, HttpMethod.GET, "/me", null)).containsKey("deletionAt");
        assertThat(list(ana, "/workspaces")).hasSize(2);
        assertThat(list(ana, "/workspaces/" + home + "/members")).hasSize(2);
        call(ana, home, HttpMethod.GET, "/reports/export.csv?from=2026-01-01&to=2026-12-31", null).expectStatus().isOk();
        // Cambiar lo elegido no la vuelve a sacar
        send(ana, null, HttpMethod.POST, "/me/deletion", Map.of("password", PASSWORD, "spaces", List.of(transfer(home, beto))));
        send(ana, null, HttpMethod.GET, "/me", null);
        // Nada más, ni leer ni escribir, ni lo que no existe
        for (String path : List.of("/accounts", "/audit-log", "/reports/monthly", "/workspaces/" + home, "/workspaces/" + home + "/invitations",
                "/me/sessions", "/no-existe")) {
            refused(call(ana, home, HttpMethod.GET, path, null), 403, "ACCOUNT_LEAVING");
        }
        refused(call(ana, null, HttpMethod.PUT, "/me", Map.of("name", "Otra")), 403, "ACCOUNT_LEAVING");
        refused(post(ana, "/workspaces", Map.of("name", "Nuevo", "baseCurrency", "PEN", "timezone", "America/Lima")), 403, "ACCOUNT_LEAVING");
        refused(leave(ana, home), 403, "ACCOUNT_LEAVING");
        // Para los demás no cambia nada
        call(beto, home, HttpMethod.GET, "/accounts", null).expectStatus().isOk();

        // Al recuperarla, la misma sesión vuelve a servir para todo
        send(ana, null, HttpMethod.DELETE, "/me/deletion", null);
        call(ana, home, HttpMethod.GET, "/accounts", null).expectStatus().isOk();
    }

    @Test
    void si_se_arrepiente_no_se_borra_nada() {
        String shop = shared(ana, "Tienda", Map.of(beto, "EDITOR"));
        request(ana, List.of(delete(shop)));
        assertThat(send(ana, null, HttpMethod.DELETE, "/me/deletion", null)).doesNotContainKey("deletionAt");
        assertThat(list(beto, "/workspaces")).noneMatch(w -> w.containsKey("deletionAt"));
        assertThat(count("account_deletion_spaces", "user_id = '" + ana.id() + "'")).isZero();
        letTimePass(ana);
        assertThat(roles(ana, shop)).hasSize(2);
        send(ana, null, HttpMethod.DELETE, "/me/deletion", null);   // sin haberla pedido no cambia nada
    }

    @Test
    void recuperarla_y_volver_a_pedirlo_empieza_un_plazo_nuevo() {
        request(ana, List.of());
        // Han pasado 10 días: quedan 4
        sql("UPDATE users SET deletion_at = now() + interval '4 days' WHERE id = '" + ana.id() + "'");
        login(ana);
        send(ana, null, HttpMethod.DELETE, "/me/deletion", null);
        Instant asked = Instant.now();
        Instant day = Instant.parse(request(ana, List.of()).get("deletionAt").toString());
        assertThat(day).isBetween(asked.plus(Duration.ofDays(14)).minusSeconds(5), Instant.now().plus(Duration.ofDays(14)).plusSeconds(5));
    }

    @Test
    void si_la_persona_elegida_se_va_el_espacio_se_borra_y_los_demas_lo_saben() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR", carla, "VIEWER"));
        request(ana, List.of(transfer(home, carla)));
        assertThat(list(beto, "/workspaces")).noneMatch(w -> w.containsKey("deletionAt"));
        call(carla, null, HttpMethod.DELETE, "/workspaces/" + home + "/members/" + carla.id(), null).expectStatus().isNoContent();
        assertThat(list(beto, "/workspaces")).filteredOn(w -> w.containsKey("deletionAt")).extracting(w -> w.get("name")).containsExactly("Hogar");
        // Ella también, y por qué: puede elegir a otra persona
        assertThat(list(ana, "/workspaces")).filteredOn(w -> w.get("id").equals(home)).extracting(w -> w.get("deletionReason")).containsExactly("NEW_OWNER_LEFT");
        letTimePass(ana);
        assertThat(count("workspaces", "id = '" + home + "'")).isZero();
        assertThat(list(beto, "/workspaces")).extracting(w -> w.get("id")).containsExactly(beto.space());
    }

    @Test
    void volver_a_pedirlo_reemplaza_lo_elegido() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR"));
        request(ana, List.of(delete(home)));
        request(ana, List.of(transfer(home, beto)));
        assertThat(list(beto, "/workspaces")).noneMatch(w -> w.containsKey("deletionAt"));
        letTimePass(ana);
        assertThat(roles(beto, home)).isEqualTo(Map.of("Beto", "OWNER"));
    }

    @Test
    void si_la_persona_elegida_se_va_puede_elegir_a_otra() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR", carla, "VIEWER"));
        Object day = request(ana, List.of(transfer(home, carla))).get("deletionAt");
        leave(carla, home).expectStatus().isNoContent();
        // La base guarda microsegundos
        assertThat(day.toString().substring(0, 23)).isEqualTo(request(ana, List.of(transfer(home, beto))).get("deletionAt").toString().substring(0, 23));
        assertThat(list(beto, "/workspaces")).noneMatch(w -> w.containsKey("deletionAt"));
        letTimePass(ana);
        assertThat(roles(beto, home)).isEqualTo(Map.of("Beto", "OWNER"));
    }

    @Test
    void si_la_persona_elegida_se_va_a_ultima_hora_hay_3_dias_para_elegir_a_otra() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR", carla, "VIEWER"));
        String oneDayLeft = "UPDATE users SET deletion_at = now() + interval '1 day' WHERE id = '" + ana.id() + "'";
        request(ana, List.of(transfer(home, carla)));
        sql(oneDayLeft);
        leave(carla, home).expectStatus().isNoContent();
        assertThat(daysLeft(ana)).isEqualTo(3);
        // Los demás ven la misma fecha, y elegir a otra persona no la vuelve a mover
        assertThat(list(beto, "/workspaces")).filteredOn(w -> w.get("id").equals(home)).extracting(w -> w.get("deletionAt"))
                .containsExactly(send(ana, null, HttpMethod.GET, "/me", null).get("deletionAt"));
        request(ana, List.of(transfer(home, beto)));
        assertThat(daysLeft(ana)).isEqualTo(3);
        // Beto también se va, por el otro camino: otros 3 días
        sql(oneDayLeft);
        request(beto, List.of());
        assertThat(daysLeft(ana)).isEqualTo(3);
        // Con tiempo de sobra, ni al recuperarla, no se toca
        sql("UPDATE users SET deletion_at = now() + interval '9 days' WHERE id = '" + ana.id() + "'");
        send(beto, null, HttpMethod.DELETE, "/me/deletion", null);
        request(beto, List.of());
        assertThat(daysLeft(ana)).isEqualTo(9);
        send(ana, null, HttpMethod.DELETE, "/me/deletion", null);
        deletions.postpone(new UserId(UUID.fromString(ana.id())), Instant.now().plus(Duration.ofDays(3))).block();
        assertThat(send(ana, null, HttpMethod.GET, "/me", null)).doesNotContainKey("deletionAt");
    }

    private Map<String, Object> outsider(String space, Person who) {
        return Map.of("workspaceId", space, "action", "INVITE", "email", who.email());
    }

    /** El enlace solo va en el correo: aquí se cambia por uno conocido. */
    private String linkOf(String space, Person who) {
        String token = UUID.randomUUID().toString();
        sql("UPDATE invitations SET token_hash = '" + tokens.hash(token) + "' WHERE workspace_id = '" + space + "' AND email = '" + who.email()
                + "' AND revoked_at IS NULL");
        return token;
    }

    @Test
    void alguien_de_fuera_acepta_y_se_queda_con_el_espacio_ese_dia() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR"));
        request(ana, List.of(outsider(home, carla)));
        // Mientras no acepte, todos ven que se borraría
        assertThat(reasonOf(home)).isEqualTo("NEW_OWNER_PENDING");
        assertThat(list(beto, "/workspaces")).filteredOn(w -> w.get("id").equals(home)).allMatch(w -> w.containsKey("deletionAt"));
        String token = linkOf(home, carla);
        Object day = send(ana, null, HttpMethod.GET, "/me", null).get("deletionAt");
        assertThat(send(null, null, HttpMethod.POST, "/invitations/preview", Map.of("token", token)))
                .containsEntry("role", "OWNER").containsEntry("handoverAt", day).containsEntry("expiresAt", day);
        refused(post(beto, "/invitations/accept", Map.of("token", token)), 403, "INVITATION_EMAIL_MISMATCH");
        assertThat(send(carla, null, HttpMethod.POST, "/invitations/accept", Map.of("token", token))).containsEntry("role", "EDITOR");
        assertThat(roles(beto, home)).isEqualTo(Map.of("Ana Torres", "OWNER", "Beto", "EDITOR", "Carla", "EDITOR"));
        assertThat(reasonOf(home)).isNull();
        assertThat(promisedTo(carla)).containsExactly("Hogar");
        letTimePass(ana);
        assertThat(roles(beto, home)).isEqualTo(Map.of("Beto", "EDITOR", "Carla", "OWNER"));
    }

    @Test
    void si_nadie_acepta_el_espacio_se_borra() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR"));
        request(ana, List.of(outsider(home, carla), outsider(ana.space(), carla)));
        String token = linkOf(home, carla);
        letTimePass(ana);
        assertThat(count("workspaces", "id IN ('" + home + "', '" + ana.space() + "')")).isZero();
        refused(post(carla, "/invitations/accept", Map.of("token", token)), 404, "TOKEN_INVALID_OR_EXPIRED");
    }

    @Test
    void si_rechaza_a_ultima_hora_hay_3_dias_para_elegir_a_otra_y_las_demas_invitaciones_duran_lo_mismo() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR"));
        request(ana, List.of(outsider(home, carla), outsider(ana.space(), beto)));
        String token = linkOf(home, carla);
        sql("UPDATE users SET deletion_at = now() + interval '1 day' WHERE id = '" + ana.id() + "'");
        sql("UPDATE invitations SET expires_at = now() + interval '1 day' WHERE invited_by = '" + ana.id() + "'");
        call(null, null, HttpMethod.POST, "/invitations/decline", Map.of("token", token)).expectStatus().isNoContent();
        assertThat(reasonOf(home)).isEqualTo("NEW_OWNER_LEFT");
        assertThat(daysLeft(ana)).isEqualTo(3);
        assertThat(count("invitations", "workspace_id = '" + ana.space() + "' AND expires_at > now() + interval '2 days'")).isOne();
        // Otra vez no: ya no está pendiente, ni mueve la fecha
        refused(call(null, null, HttpMethod.POST, "/invitations/decline", Map.of("token", token)), 404, "TOKEN_INVALID_OR_EXPIRED");
    }

    @Test
    void elegir_otra_cosa_o_recuperar_la_cuenta_anula_la_invitacion() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR"));
        request(ana, List.of(outsider(home, carla)));
        String first = linkOf(home, carla);
        request(ana, List.of(outsider(home, carla)));
        String second = linkOf(home, carla);
        refused(post(carla, "/invitations/accept", Map.of("token", first)), 404, "TOKEN_INVALID_OR_EXPIRED");
        send(ana, null, HttpMethod.DELETE, "/me/deletion", null);
        refused(post(carla, "/invitations/accept", Map.of("token", second)), 404, "TOKEN_INVALID_OR_EXPIRED");
        assertThat(roles(ana, home)).isEqualTo(Map.of("Ana Torres", "OWNER", "Beto", "EDITOR"));
    }

    @Test
    void a_quien_ya_es_miembro_no_se_le_invita_y_sin_todo_en_regla_no_se_guarda_nada() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR"));
        refused(ask(ana, List.of(outsider(home, beto))), 409, "ALREADY_MEMBER");
        refused(ask(ana, List.of(Map.of("workspaceId", home, "action", "INVITE"))), 400, "VALIDATION_ERROR");
        refused(ask(ana, List.of(Map.of("workspaceId", home, "action", "INVITE", "email", "a@correo.com", "newOwnerId", beto.id()))), 400, "VALIDATION_ERROR");
        // Falta decidir sobre «Hogar»: la otra invitación tampoco sale
        refused(ask(ana, List.of(outsider(ana.space(), carla))), 422, "SPACE_DECISION_REQUIRED");
        assertThat(count("invitations", "invited_by = '" + ana.id() + "'")).isZero();
        assertThat(send(ana, null, HttpMethod.GET, "/me", null)).doesNotContainKey("deletionAt");
    }

    @Test
    void todos_los_espacios_a_la_misma_persona_con_una_sola_invitacion() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR"));
        request(ana, List.of(outsider(home, carla), outsider(ana.space(), carla)));
        // Otra persona también le ofrece uno: no se mezcla
        String other = shared(beto, "De Beto", Map.of());
        inviteOwner(beto, other, carla);
        String token = linkOf(ana.space(), carla);
        assertThat(send(null, null, HttpMethod.POST, "/invitations/preview", Map.of("token", token))).containsEntry("otherWorkspaces", List.of("Hogar"));
        send(carla, null, HttpMethod.POST, "/invitations/accept", Map.of("token", token));
        assertThat(promisedTo(carla)).hasSize(2).contains("Hogar");
        assertThat(roles(beto, other)).isEqualTo(Map.of("Beto", "OWNER"));
        letTimePass(ana);
        assertThat(roles(carla, home)).isEqualTo(Map.of("Beto", "EDITOR", "Carla", "OWNER"));
        assertThat(roles(carla, ana.space())).isEqualTo(Map.of("Carla", "OWNER"));
    }

    @Test
    void rechazar_responde_por_todos() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR"));
        request(ana, List.of(outsider(home, carla), outsider(ana.space(), carla)));
        call(null, null, HttpMethod.POST, "/invitations/decline", Map.of("token", linkOf(home, carla))).expectStatus().isNoContent();
        assertThat(reasonOf(home)).isEqualTo("NEW_OWNER_LEFT");
        assertThat(reasonOf(ana.space())).isEqualTo("NEW_OWNER_LEFT");
    }

    private WebTestClient.ResponseSpec ask(Person who, List<Map<String, Object>> spaces) {
        return post(who, "/me/deletion", Map.of("password", PASSWORD, "spaces", spaces));
    }

    private String inviteOwner(Person owner, String space, Person who) {
        String link = (String) send(owner, null, HttpMethod.POST, "/workspaces/" + space + "/invitations",
                Map.of("email", who.email(), "role", "OWNER", "password", PASSWORD, "sendEmail", false)).get("link");
        return link.substring(link.indexOf("#token=") + 7);
    }

    @Test
    void pasar_un_espacio_a_alguien_de_fuera_es_cuando_acepta() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR"));
        String token = inviteOwner(ana, home, carla);
        assertThat(roles(ana, home)).isEqualTo(Map.of("Ana Torres", "OWNER", "Beto", "EDITOR"));
        assertThat(send(null, null, HttpMethod.POST, "/invitations/preview", Map.of("token", token))).containsEntry("role", "OWNER").doesNotContainKey("handoverAt");
        assertThat(send(carla, null, HttpMethod.POST, "/invitations/accept", Map.of("token", token))).containsEntry("role", "OWNER");
        assertThat(roles(carla, home)).isEqualTo(Map.of("Carla", "OWNER", "Beto", "EDITOR"));
        assertThat(list(ana, "/workspaces")).extracting(w -> w.get("id")).containsExactly(ana.space());
        assertThat(count("audit_log", "workspace_id = '" + home + "' AND entity = 'member'")).isEqualTo(3);
    }

    @Test
    void solo_vale_la_ultima_invitacion_a_ser_dueno_y_ninguna_si_el_espacio_ya_es_de_otra_persona() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR"));
        refused(post(ana, "/workspaces/" + home + "/invitations", Map.of("email", carla.email(), "role", "OWNER", "password", "otra")), 422, "CURRENT_PASSWORD_INCORRECT");
        refused(post(ana, "/workspaces/" + ana.space() + "/transfer", Map.of("password", PASSWORD, "newOwnerId", carla.id())), 404, "MEMBER_NOT_FOUND");
        String first = inviteOwner(ana, home, carla);
        Person dani = register("Dani");
        String second = inviteOwner(ana, home, dani);
        refused(post(carla, "/invitations/accept", Map.of("token", first)), 404, "TOKEN_INVALID_OR_EXPIRED");
        give(ana, home, beto).expectStatus().isNoContent();
        assertThat(list(beto, "/workspaces/" + home + "/invitations")).isEmpty();
        refused(post(dani, "/invitations/accept", Map.of("token", second)), 404, "TOKEN_INVALID_OR_EXPIRED");
        // Aunque quedara una: quien la envió ya no es el dueño
        sql("UPDATE invitations SET revoked_at = NULL WHERE token_hash = '" + tokens.hash(second) + "'");
        refused(post(dani, "/invitations/accept", Map.of("token", second)), 404, "TOKEN_INVALID_OR_EXPIRED");
        // Ni aunque haya vuelto con otro rol
        join(home, ana, "EDITOR");
        refused(post(dani, "/invitations/accept", Map.of("token", second)), 404, "TOKEN_INVALID_OR_EXPIRED");
        assertThat(roles(beto, home)).isEqualTo(Map.of("Beto", "OWNER", "Ana Torres", "EDITOR"));
    }

    /** Solo se responde por todos cuando los deja quien elimina su cuenta. */
    @Test
    void sin_eliminar_la_cuenta_cada_invitacion_va_por_su_lado() {
        String home = shared(ana, "Hogar", Map.of());
        String beach = shared(ana, "Playa", Map.of());
        String token = inviteOwner(ana, home, carla);
        inviteOwner(ana, beach, carla);
        send(carla, null, HttpMethod.POST, "/invitations/accept", Map.of("token", token));
        assertThat(roles(ana, beach)).isEqualTo(Map.of("Ana Torres", "OWNER"));
        assertThat(list(ana, "/workspaces/" + beach + "/invitations")).hasSize(1);
    }

    @Test
    void el_unico_espacio_tampoco_se_pasa_a_alguien_de_fuera() {
        refused(post(ana, "/workspaces/" + ana.space() + "/invitations", Map.of("email", carla.email(), "role", "OWNER", "password", PASSWORD)), 422, "LAST_WORKSPACE");
    }

    /** Guardar otra elección a la vez que se mueve la fecha no trae de vuelta la antigua. */
    @Test
    void programarla_otra_vez_nunca_adelanta_la_fecha() {
        UserId id = new UserId(UUID.fromString(ana.id()));
        deletions.schedule(id, Instant.now().plus(Duration.ofDays(3)), List.of()).block();
        deletions.schedule(id, Instant.now().plus(Duration.ofDays(1)), List.of()).block();
        assertThat(daysLeft(ana)).isEqualTo(3);
    }

    private long daysLeft(Person who) {
        return db.sql("SELECT round(extract(epoch FROM deletion_at - now()) / 86400)::bigint AS days FROM users WHERE id = '" + who.id() + "'")
                .map((row, metadata) -> row.get("days", Long.class)).one().block();
    }

    /** Su cuenta aún existe cuando llega el día de la otra, pero no por mucho: el espacio acabaría en manos de nadie sabe quién. */
    @Test
    void si_la_persona_elegida_tambien_pide_la_baja_cuenta_como_que_se_fue() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR", carla, "VIEWER"));
        request(ana, List.of(transfer(home, carla)));
        assertThat(promisedTo(carla)).containsExactly("Hogar");
        assertThat(promisedTo(beto)).isEmpty();
        request(carla, List.of());
        assertThat(reasonOf(home)).isEqualTo("NEW_OWNER_LEFT");
        assertThat(list(ana, "/workspaces/" + home + "/members")).filteredOn(m -> Boolean.TRUE.equals(m.get("leaving")))
                .extracting(m -> m.get("name")).containsExactly("Ana Torres", "Carla");
        // Si ella se arrepiente, vuelve a valer
        send(carla, null, HttpMethod.DELETE, "/me/deletion", null);
        assertThat(reasonOf(home)).isNull();
        request(carla, List.of());
        letTimePass(ana);
        assertThat(count("workspaces", "id = '" + home + "'")).isZero();
        assertThat(promisedTo(carla)).isEmpty();
    }

    @Test
    void un_espacio_que_su_dueno_ya_elimino_no_se_promete_a_nadie() {
        String home = shared(ana, "Hogar", Map.of(carla, "VIEWER"));
        request(ana, List.of(transfer(home, carla)));
        sql("UPDATE workspaces SET deletion_at = now() + interval '1 day' WHERE id = '" + home + "'");
        assertThat(promisedTo(carla)).isEmpty();
        sql("UPDATE workspaces SET deletion_at = NULL WHERE id = '" + home + "'");
        assertThat(promisedTo(carla)).hasSize(1);
        leave(carla, home).expectStatus().isNoContent();
        assertThat(promisedTo(carla)).isEmpty();
    }

    private List<String> promisedTo(Person heir) {
        return deletions.promisedTo(new UserId(UUID.fromString(heir.id()))).map(PromisedSpace::name).collectList().block();
    }

    private Object reasonOf(String space) {
        return list(ana, "/workspaces").stream().filter(w -> w.get("id").equals(space)).findFirst().orElseThrow().get("deletionReason");
    }

    @Test
    void al_pedir_la_baja_las_invitaciones_dejan_de_servir_y_no_se_puede_invitar() {
        String token = invite(ana, ana.space(), beto);
        request(ana, List.of());
        refused(post(beto, "/invitations/accept", Map.of("token", token)), 404, "TOKEN_INVALID_OR_EXPIRED");
        assertThat(list(beto, "/workspaces")).hasSize(1);
        refused(post(ana, "/workspaces/" + ana.space() + "/invitations", Map.of("email", beto.email(), "role", "VIEWER")), 403, "ACCOUNT_LEAVING");
        send(ana, null, HttpMethod.DELETE, "/me/deletion", null);
        // La anterior sigue sin servir; una nueva, sí
        refused(post(beto, "/invitations/accept", Map.of("token", token)), 404, "TOKEN_INVALID_OR_EXPIRED");
        post(beto, "/invitations/accept", Map.of("token", invite(ana, ana.space(), beto))).expectStatus().is2xxSuccessful();
    }

    /** Se lo pasaron cuando ya se iba: nadie le preguntó qué hacer con él, y no se borra lo de otros sin preguntar. */
    @Test
    void un_espacio_recibido_despues_de_pedir_la_baja_pasa_a_un_editor() {
        Person abel = register("Abel");
        String home = shared(beto, "Hogar", Map.of(ana, "EDITOR", abel, "VIEWER", carla, "EDITOR"));
        request(ana, List.of());
        // Ya no se puede desde la app: solo si las dos cosas pasan a la vez
        refused(give(beto, home, ana), 422, "NEW_OWNER_LEAVING");
        sql("DELETE FROM memberships WHERE workspace_id = '" + home + "' AND user_id = '" + beto.id() + "'");
        sql("UPDATE memberships SET role = 'OWNER' WHERE workspace_id = '" + home + "' AND user_id = '" + ana.id() + "'");
        letTimePass(ana);
        assertThat(roles(carla, home)).isEqualTo(Map.of("Abel", "VIEWER", "Carla", "OWNER"));
    }

    // Eliminar un espacio, pasarlo o salir de él

    private WebTestClient.ResponseSpec post(Person who, String path, Object body) {
        return call(who, null, HttpMethod.POST, path, body);
    }

    private WebTestClient.ResponseSpec drop(Person who, String space, String password) {
        return post(who, "/workspaces/" + space + "/deletion", Map.of("password", password));
    }

    private WebTestClient.ResponseSpec give(Person who, String space, Person heir) {
        return post(who, "/workspaces/" + space + "/transfer", Map.of("password", PASSWORD, "newOwnerId", heir.id()));
    }

    private WebTestClient.ResponseSpec leave(Person who, String space) {
        return post(who, "/workspaces/" + space + "/leave", Map.of("password", PASSWORD));
    }

    private static void refused(WebTestClient.ResponseSpec response, int status, String code) {
        response.expectStatus().isEqualTo(status).expectBody().jsonPath("$.code").isEqualTo(code);
    }

    private String invite(Person owner, String space, Person guest) {
        String link = (String) send(owner, null, HttpMethod.POST, "/workspaces/" + space + "/invitations",
                Map.of("email", guest.email(), "role", "EDITOR")).get("link");
        return link.substring(link.indexOf("#token=") + "#token=".length());
    }

    private void letSpaceTimePass(String space) {
        sql("UPDATE workspaces SET deletion_at = now() - interval '1 second' WHERE id = '" + space + "' AND deletion_at IS NOT NULL");
        workspaces.eraseDue().block();
    }

    @Test
    void eliminar_un_espacio_lo_borra_entero_pasado_el_plazo_y_solo_ese() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR"));
        fill(ana, home);
        fill(ana, ana.space());
        Map<String, Long> mine = rowsOf(ana.space());
        String token = invite(ana, home, carla);
        drop(ana, home, PASSWORD).expectStatus().isOk().expectBody().jsonPath("$.deletionReason").isEqualTo("SPACE").jsonPath("$.deletionAt").exists();
        workspaces.eraseDue().block();
        assertThat(list(beto, "/workspaces")).filteredOn(w -> "SPACE".equals(w.get("deletionReason"))).extracting(w -> w.get("id")).containsExactly(home);
        refused(post(carla, "/invitations/accept", Map.of("token", token)), 404, "TOKEN_INVALID_OR_EXPIRED");
        refused(post(ana, "/workspaces/" + home + "/invitations", Map.of("email", carla.email(), "role", "VIEWER")), 409, "DELETION_SCHEDULED");

        letSpaceTimePass(home);

        assertThat(rowsOf(home).values()).containsOnly(0L);
        assertThat(list(beto, "/workspaces")).extracting(w -> w.get("id")).containsExactly(beto.space());
        assertThat(rowsOf(ana.space())).isEqualTo(mine);
    }

    @Test
    void conservar_un_espacio_lo_deja_como_estaba() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR"));
        drop(ana, home, PASSWORD).expectStatus().isOk();
        refused(call(beto, null, HttpMethod.DELETE, "/workspaces/" + home + "/deletion", null), 403, "ROLE_INSUFFICIENT");
        assertThat(send(ana, null, HttpMethod.DELETE, "/workspaces/" + home + "/deletion", null)).doesNotContainKeys("deletionAt", "deletionReason");
        letSpaceTimePass(home);
        assertThat(roles(beto, home)).hasSize(2);
    }

    /** Entre buscar los que cumplieron su plazo y borrar uno, su dueño pudo conservarlo. */
    @Test
    void conservarlo_en_el_ultimo_momento_tambien_vale() {
        String home = shared(ana, "Hogar", Map.of());
        assertThat(deletions.deleteWorkspaceIfDue(new WorkspaceId(UUID.fromString(home)), Instant.now()).block()).isFalse();
        assertThat(count("workspaces", "id = '" + home + "'")).isOne();
    }

    @Test
    void volver_a_eliminar_un_espacio_no_mueve_la_fecha() {
        String home = shared(ana, "Hogar", Map.of());
        drop(ana, home, PASSWORD).expectStatus().isOk();
        sql("UPDATE workspaces SET deletion_at = now() + interval '2 days' WHERE id = '" + home + "'");
        drop(ana, home, PASSWORD).expectStatus().isOk();
        assertThat(count("workspaces", "id = '" + home + "' AND deletion_at < now() + interval '3 days'")).isOne();
    }

    @Test
    void eliminar_pasar_y_salir_piden_la_contrasena_y_el_rol() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR"));
        refused(drop(ana, home, "otra"), 422, "CURRENT_PASSWORD_INCORRECT");
        refused(post(ana, "/workspaces/" + home + "/transfer", Map.of("password", "otra", "newOwnerId", beto.id())), 422, "CURRENT_PASSWORD_INCORRECT");
        refused(post(beto, "/workspaces/" + home + "/leave", Map.of("password", "otra")), 422, "CURRENT_PASSWORD_INCORRECT");
        refused(drop(beto, home, PASSWORD), 403, "ROLE_INSUFFICIENT");
        refused(give(beto, home, beto), 400, "VALIDATION_ERROR");
        refused(give(beto, home, ana), 403, "ROLE_INSUFFICIENT");
        refused(drop(carla, home, PASSWORD), 403, "NOT_A_MEMBER");
        refused(leave(carla, home), 403, "NOT_A_MEMBER");
        refused(give(ana, home, carla), 404, "MEMBER_NOT_FOUND");
        refused(leave(ana, home), 422, "CANNOT_REMOVE_OWNER");
        assertThat(roles(ana, home)).isEqualTo(Map.of("Ana Torres", "OWNER", "Beto", "EDITOR"));
        leave(beto, home).expectStatus().isNoContent();
        assertThat(roles(ana, home)).isEqualTo(Map.of("Ana Torres", "OWNER"));
    }

    @Test
    void siempre_queda_un_espacio() {
        refused(drop(ana, ana.space(), PASSWORD), 422, "LAST_WORKSPACE");
        join(ana.space(), carla, "EDITOR");
        refused(give(ana, ana.space(), carla), 422, "LAST_WORKSPACE");
        String home = shared(ana, "Hogar", Map.of());
        drop(ana, home, PASSWORD).expectStatus().isOk();
        // El otro ya se va a borrar: tampoco cuenta
        refused(drop(ana, ana.space(), PASSWORD), 422, "LAST_WORKSPACE");
        // Uno compartido sí, mientras no se vaya a borrar
        join(beto.space(), ana, "VIEWER");
        drop(ana, ana.space(), PASSWORD).expectStatus().isOk();
    }

    @Test
    void quien_llega_invitado_no_estrena_un_espacio_que_no_pidio() {
        String email = UUID.randomUUID() + "@correo.com";
        String token = (String) send(null, null, HttpMethod.POST, "/auth/register",
                Map.of("name", "Luis", "email", email, "password", PASSWORD, "createWorkspace", false)).get("accessToken");
        Person luis = new Person((String) send(new Person(null, email, token, null), null, HttpMethod.GET, "/me", null).get("id"), email, token, null);
        assertThat(list(luis, "/workspaces")).isEmpty();
        post(luis, "/invitations/accept", Map.of("token", invite(ana, ana.space(), luis))).expectStatus().is2xxSuccessful();
        assertThat(list(luis, "/workspaces")).extracting(w -> w.get("id")).containsExactly(ana.space());
        // Puede salir aunque sea el único: después crea el suyo si quiere
        leave(luis, ana.space()).expectStatus().isNoContent();
        assertThat(list(luis, "/workspaces")).isEmpty();
        post(luis, null, "/workspaces", Map.of("name", "Propio", "baseCurrency", "PEN", "timezone", "America/Lima"));
        assertThat(list(luis, "/workspaces")).hasSize(1);
    }

    @Test
    void pasar_un_espacio_es_en_el_momento_y_quien_lo_pasa_sale() {
        String home = shared(ana, "Hogar", Map.of(beto, "VIEWER", carla, "EDITOR"));
        fill(ana, home);
        String token = invite(ana, home, register("Abel"));
        drop(ana, home, PASSWORD).expectStatus().isOk();
        long accounts = count("accounts", "workspace_id = '" + home + "'");
        give(ana, home, beto).expectStatus().isNoContent();
        assertThat(roles(beto, home)).isEqualTo(Map.of("Beto", "OWNER", "Carla", "EDITOR"));
        assertThat(list(beto, "/workspaces")).noneMatch(w -> w.containsKey("deletionAt"));
        assertThat(count("accounts", "workspace_id = '" + home + "'")).isEqualTo(accounts);
        assertThat(list(ana, "/workspaces")).extracting(w -> w.get("id")).containsExactly(ana.space());
        assertThat(entries(beto, home)).filteredOn(e -> "member".equals(e.get("entity"))).extracting(e -> e.get("action"))
                .contains("UPDATE", "DELETE");
        assertThat(token).isNotBlank();
    }

    /** Lo que el dueño anterior había elegido no puede borrar el espacio de quien lo recibió. */
    @Test
    void al_pasarlo_se_olvida_lo_que_se_habia_elegido_al_eliminar_la_cuenta() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR"));
        String other = shared(ana, "Otro", Map.of());
        request(ana, List.of(delete(home)));
        // Ya no se puede desde la app: solo si las dos cosas pasan a la vez
        workspaces.transfer(new UserId(UUID.fromString(ana.id())), new WorkspaceId(UUID.fromString(home)), PASSWORD, UUID.fromString(beto.id())).block();
        assertThat(count("account_deletion_spaces", "workspace_id = '" + home + "'")).isZero();
        sql("UPDATE users SET deletion_at = now() + interval '14 days' WHERE id = '" + beto.id() + "'");
        assertThat(list(beto, "/workspaces")).noneMatch(w -> w.containsKey("deletionAt"));
        letTimePass(ana);
        assertThat(roles(beto, home)).isEqualTo(Map.of("Beto", "OWNER"));
        assertThat(count("workspaces", "id = '" + other + "'")).isZero();
    }

    /** Si ya iba a borrar el espacio, no se le vuelve a preguntar, y se va con la cuenta. */
    @Test
    void un_espacio_que_ya_se_iba_a_borrar_no_pide_decidir() {
        String home = shared(ana, "Hogar", Map.of(beto, "EDITOR"));
        drop(ana, home, PASSWORD).expectStatus().isOk();
        refused(post(ana, "/me/deletion", Map.of("password", PASSWORD, "spaces", List.of(transfer(home, beto)))), 400, "VALIDATION_ERROR");
        request(ana, List.of());
        letTimePass(ana);
        assertThat(count("workspaces", "id = '" + home + "'")).isZero();
    }

    @Test
    void unos_dias_antes_se_recuerda_una_sola_vez() {
        request(ana, List.of(delete(ana.space())));
        String reminded = "id = '" + ana.id() + "' AND deletion_reminded_at IS NOT NULL";
        accounts.remindDue().block();
        assertThat(count("users", reminded)).isZero();   // aún faltan 14 días

        sql("UPDATE users SET email_verified_at = now(), deletion_at = now() + interval '2 days' WHERE id = '" + ana.id() + "'");
        assertThat(accounts.remindDue().block()).isOne();
        assertThat(count("users", reminded)).isOne();
        assertThat(accounts.remindDue().block()).isZero();
    }

    /** Publicado, el servidor duerme si nadie lo usa: la fecha puede pasar con él apagado. */
    @Test
    void si_no_se_pudo_recordar_a_tiempo_se_aplaza_y_se_avisa_antes_de_borrar() {
        request(ana, List.of(delete(ana.space())));
        sql("UPDATE users SET email_verified_at = now(), deletion_at = now() - interval '1 day' WHERE id = '" + ana.id() + "'");
        assertThat(accounts.remindDue().block()).isOne();
        accounts.eraseDue().block();
        assertThat(count("users", "id = '" + ana.id() + "' AND disabled_at IS NULL AND deletion_reminded_at IS NOT NULL "
                + "AND deletion_at BETWEEN now() + interval '71 hours' AND now() + interval '73 hours'")).isOne();
        letTimePass(ana);
        assertThat(count("users", "id = '" + ana.id() + "' AND disabled_at IS NOT NULL")).isOne();
    }

    /** Sin un correo confirmado no hay a quién avisar. */
    @Test
    void sin_correo_confirmado_se_borra_en_su_fecha() {
        request(ana, List.of(delete(ana.space())));
        sql("UPDATE users SET email_verified_at = NULL, deletion_at = now() - interval '1 day' WHERE id = '" + ana.id() + "'");
        accounts.remindDue().block();
        accounts.eraseDue().block();
        assertThat(count("users", "id = '" + ana.id() + "' AND disabled_at IS NOT NULL")).isOne();
    }

    /** Dos cosas a la vez sobre los mismos miembros: pase lo que pase, el espacio conserva un dueño, y uno solo. */
    @Test
    void pasar_un_espacio_a_quien_se_va_en_ese_momento_no_lo_deja_sin_dueno() {
        for (int i = 0; i < 12; i++) {
            String space = shared(ana, "Hogar " + i, Map.of(beto, "EDITOR"));
            Mono<Integer> transfer = status(ana, "/workspaces/" + space + "/transfer", Map.of("password", PASSWORD, "newOwnerId", beto.id()));
            Mono<Integer> leave = status(beto, "/workspaces/" + space + "/leave", Map.of("password", PASSWORD));
            List<Integer> answers = Mono.zip(transfer, leave, List::of).block();
            assertThat(answers).allMatch(status -> status < 500).contains(204);
            assertThat(count("memberships", "workspace_id = '" + space + "' AND role = 'OWNER'")).as("respuestas %s", answers).isOne();
        }
    }

    private Mono<Integer> status(Person who, String path, Object body) {
        return Mono.fromSupplier(() -> call(who, null, HttpMethod.POST, path, body).returnResult(String.class).getStatus().value()).subscribeOn(Schedulers.boundedElastic());
    }
}
