package com.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.backups.domain.BackupTable;
import com.finanzas.shared.web.Downloads;
import com.finanzas.support.PostgresDatabase;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.junit.jupiter.Testcontainers;

/** La copia de seguridad de principio a fin, por HTTP y con PostgreSQL: lo que se carga tiene que ser lo que había. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {"app.recurring.job-enabled=false",
        "app.cleanup.job-enabled=false", "app.account-deletion.job-enabled=false", "app.mail.enabled=false",
        "app.identity.email-verification=false", "app.rate-limit.max-registrations=1000", "app.rate-limit.max-requests=1000",
        "spring.webflux.multipart.max-disk-usage-per-part=20MB"})
class BackupTest {

    private static final String PASSWORD = "MiClave2026";
    private static final Pattern UUIDS = Pattern.compile("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");
    /** Lo que no se copia: lo pone el servidor, o solo servía donde estaba. */
    private static final Set<String> NOT_COPIED = Set.of("workspace_id", "created_by", "version", "transactions.metadata", "assets.storage_key");
    private static final Set<String> OTHER_TABLES = Set.of("usage_counters", "users", "workspaces", "memberships", "invitations", "refresh_tokens",
            "password_reset_tokens", "email_verification_tokens", "account_deletion_spaces", "import_batches", "import_rows", "audit_log",
            "flyway_schema_history");

    private record Person(String id, String token, String space) {
    }

    @LocalServerPort
    private int port;

    private final DatabaseClient db = PostgresDatabase.client();
    private Person ana;
    private Person beto;
    /** Los ids de lo que crea {@link #fill}, por su nombre. */
    private final Map<String, String> ids = new HashMap<>();

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresDatabase.configure(registry);
    }

    @BeforeEach
    void people() {
        ana = register("Ana");
        beto = register("Beto");
    }

    private WebTestClient.RequestBodySpec call(Person who, String space, HttpMethod method, String path) {
        WebTestClient client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port + "/api/v1")
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(64 * 1024 * 1024)).build();
        var request = client.method(method).uri(path);
        if (who != null) {
            request.header("Authorization", "Bearer " + who.token());
        }
        return space == null ? request : request.header("X-Workspace-Id", space);
    }

    private Map<String, Object> object(WebTestClient.ResponseSpec response) {
        return response.expectStatus().is2xxSuccessful().expectBody(new ParameterizedTypeReference<Map<String, Object>>() { })
                .returnResult().getResponseBody();
    }

    private List<Map<String, Object>> spaces(Person who) {
        return call(who, null, HttpMethod.GET, "/workspaces").exchange().expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<List<Map<String, Object>>>() { }).returnResult().getResponseBody();
    }

    private Person register(String name) {
        String token = (String) object(call(null, null, HttpMethod.POST, "/auth/register").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", name, "email", UUID.randomUUID() + "@correo.com", "password", PASSWORD)).exchange()).get("accessToken");
        Person person = new Person(null, token, null);
        return new Person((String) object(call(person, null, HttpMethod.GET, "/me").exchange()).get("id"), token,
                (String) spaces(person).getFirst().get("id"));
    }

    private void sql(String statement) {
        db.sql(statement).fetch().rowsUpdated().block();
    }

    private long count(String table, String where) {
        return db.sql("SELECT count(*) AS n FROM " + table + " WHERE " + where).map(row -> row.get("n", Long.class)).one().block();
    }

    private String download(Person who, String space) {
        byte[] body = call(who, space, HttpMethod.GET, "/backups").exchange().expectStatus().isOk()
                .expectBody().returnResult().getResponseBody();
        return new String(body, StandardCharsets.UTF_8);
    }

    private WebTestClient.ResponseSpec restore(Person who, String file, Map<String, String> fields) {
        MultipartBodyBuilder form = new MultipartBodyBuilder();
        if (file != null) {
            form.part("file", new ByteArrayResource(file.getBytes(StandardCharsets.UTF_8))).filename("copia.finanzas");
        }
        fields.forEach(form::part);
        return call(who, null, HttpMethod.POST, "/backups/restore").bodyValue(form.build()).exchange();
    }

    private String restored(Person who, String file, Map<String, String> fields) {
        return (String) object(restore(who, file, fields).expectStatus().isCreated()).get("id");
    }

    private void rejected(WebTestClient.ResponseSpec response, int status, String code) {
        response.expectStatus().isEqualTo(status).expectBody().jsonPath("$.code").isEqualTo(code);
    }

    /** {@code #nombre} es un id propio de esta prueba; {@code @} avanza un segundo, para que el orden sea siempre el mismo. */
    private void fill(String space, String author) {
        String script = """
                INSERT INTO account_types (id, workspace_id, name, created_at, updated_at, deleted_at)
                  VALUES (#tipo, #ws, 'Cooperativa', @, @, NULL), (#tipo2, #ws, 'Quitado', @, @, @);
                INSERT INTO accounts (id, workspace_id, name, type, currency, opening_balance, archived, payment_url, created_at, updated_at, custom_type_id)
                  VALUES (#coop, #ws, 'Coop «Ñandú»', 'CUSTOM', 'PEN', 1500.50, false, 'https://banco.example.com/x', @, @, #tipo),
                         (#efectivo, #ws, 'Efectivo', 'CASH', 'USD', 0, true, NULL, @, @, NULL);
                INSERT INTO accounts (id, workspace_id, name, type, currency, closing_day, due_day, credit_limit, created_at, updated_at, deleted_at, main_card_id)
                  VALUES (#tarjetaUsd, #ws, 'Visa', 'CREDIT_CARD', 'USD', NULL, NULL, NULL, @, @, NULL, #tarjeta),
                         (#tarjeta, #ws, 'Visa', 'CREDIT_CARD', 'PEN', 20, 5, 3000, @, @, NULL, NULL), (#vieja, #ws, 'Vieja', 'CREDIT_CARD', 'PEN', 1, 2, 3, @, @, @, NULL);
                INSERT INTO card_statements (id, workspace_id, account_id, period, closing_date, due_date, statement_amount, minimum_payment, paid_at, created_at, updated_at, extra_amount, total_amount)
                  VALUES (#estado, #ws, #tarjeta, '2026-12', '2026-12-20', '2027-01-05', 250, 25, @, @, @, 40, 400.50);
                INSERT INTO categories (id, workspace_id, name, kind, archived, created_at, updated_at, deleted_at)
                  VALUES (#sub, #ws, 'Mercado', 'EXPENSE', false, @, @, NULL), (#comida, #ws, 'Comida', 'EXPENSE', false, @, @, NULL),
                         (#quitada, #ws, 'Quitada', 'INCOME', true, @, @, @);
                UPDATE categories SET parent_id = #comida WHERE id = #sub;
                INSERT INTO projects (id, workspace_id, name, status, budget_total, location, responsible, start_date, end_date, note, created_at, updated_at, deleted_at)
                  VALUES (#casa, #ws, 'Casa', 'IN_PROGRESS', 9000, 'Lima', 'Luis', '2026-01-01', '2026-12-31', E'dos\\nlíneas', @, @, NULL),
                         (#otro, #ws, 'Otro', 'IDEA', NULL, NULL, NULL, NULL, NULL, NULL, @, @, @);
                INSERT INTO project_areas (id, workspace_id, project_id, name, sort_order, created_at, updated_at, deleted_at)
                  VALUES (#cocina, #ws, #casa, 'Cocina', 2, @, @, NULL), (#area2, #ws, #casa, 'Quitada', 3, @, @, @);
                INSERT INTO project_items (id, workspace_id, project_id, area_id, name, budget_amount, start_date, end_date, sort_order, created_at, updated_at, deleted_at)
                  VALUES (#piso, #ws, #casa, #cocina, 'Piso', 800, '2026-02-01', '2026-03-01', 1, @, @, NULL), (#item2, #ws, #casa, NULL, 'Quitado', 0, NULL, NULL, 0, @, @, @);
                INSERT INTO transactions (id, workspace_id, date, type, status, amount, account_id, to_account_id, to_amount, exchange_rate, amount_base, category_id, note, project_id, project_item_id, idempotency_key, metadata, created_by, created_at, updated_at, deleted_at)
                  VALUES (#compra, #ws, '2026-12-01', 'EXPENSE', 'POSTED', 600, #tarjeta, NULL, NULL, NULL, NULL, #sub, 'Horno', #casa, #piso, 'clave-del-cliente', '{"idemHash":"x"}', #autor, @, @, NULL),
                         (#cambio, #ws, '2026-12-02', 'TRANSFER', 'POSTED', 100, #efectivo, #coop, 375.20, 3.752, 375.20, NULL, NULL, NULL, NULL, NULL, '{}', #autor, @, @, NULL),
                         (#cuota1, #ws, '2026-12-03', 'TRANSFER', 'POSTED', 200, #coop, #tarjeta, NULL, NULL, NULL, NULL, NULL, NULL, NULL, 'installment-payment:' || #compra, '{}', #autor, @, @, NULL),
                         (#interes, #ws, '2026-12-03', 'EXPENSE', 'PLANNED', 5, #coop, NULL, NULL, NULL, NULL, #comida, NULL, NULL, NULL, 'installment-interest:' || #cuota1, '{}', #autor, @, @, NULL),
                         (#fijo, #ws, '2026-12-05', 'EXPENSE', 'POSTED', 50, #coop, NULL, NULL, NULL, NULL, #comida, NULL, NULL, NULL, 'rule:' || #regla || ':2026-12', '{}', #autor, @, @, @),
                         (#semana, #ws, '2026-12-09', 'EXPENSE', 'PLANNED', 1, #coop, NULL, NULL, NULL, NULL, #comida, NULL, NULL, NULL, 'rule:' || #regla2 || ':2026-W50', '{}', #autor, @, @, @);
                INSERT INTO exchange_rates (id, workspace_id, from_currency, to_currency, date, rate, source, created_at) VALUES (#tasa, #ws, 'USD', 'PEN', '2026-12-02', 3.752, 'MANUAL', @);
                INSERT INTO recurring_rules (id, workspace_id, name, type, amount, is_estimated, account_id, category_id, day_of_month, day_of_week, start_date, end_date, active, next_run, created_at, updated_at, deleted_at)
                  VALUES (#regla, #ws, 'Luz', 'EXPENSE', 50, true, #coop, #comida, 5, NULL, '2026-01-05', '2027-12-05', true, '2027-01-05', @, @, NULL), (#regla2, #ws, 'Quitada', 'EXPENSE', 1, false, #coop, #comida, NULL, 3, '2026-01-05', NULL, false, NULL, @, @, @);
                INSERT INTO installment_plans (id, workspace_id, card_account_id, description, purchase_transaction_id, principal_amount, installments_count, interest_type, annual_rate, first_due_date, status, created_at, updated_at, deleted_at)
                  VALUES (#plan, #ws, #tarjeta, 'Horno', #compra, 600, 3, 'RATE', 0.25, '2026-12-05', 'ACTIVE', @, @, NULL), (#plan2, #ws, #tarjeta, 'Quitado', NULL, 1, 1, 'NONE', NULL, '2026-12-05', 'DONE', @, @, @);
                INSERT INTO installments (id, workspace_id, plan_id, number, due_date, estimated_amount, actual_amount, payment_transaction_id, interest_transaction_id, status, created_at, updated_at)
                  VALUES (#c1, #ws, #plan, 1, '2026-12-05', 210, 205, #cuota1, #interes, 'PAID', @, @), (#c2, #ws, #plan, 2, '2027-01-05', 210, NULL, NULL, NULL, 'PENDING', @, @);
                INSERT INTO assets (id, workspace_id, kind, mime, size_bytes, created_at) VALUES (#foto, #ws, 'GOAL_COVER', 'image/png', 300000, @);
                INSERT INTO asset_contents (asset_id, workspace_id, content) VALUES (#foto, #ws, decode(repeat('89504e470d0a00ff', 37500), 'hex'));
                INSERT INTO savings_goals (id, workspace_id, name, status, target_amount, currency, target_date, date_precision, planned_monthly, expected_return_rate, linked_account_id, priority, destination, duration_label, motivation_quote, cover_asset_id, notes, achieved_at, created_at, updated_at, deleted_at)
                  VALUES (#cusco, #ws, 'Cusco', 'ACHIEVED', 2000, 'PEN', '2027-07-01', 'MONTH', 150, 0.05, #coop, 3, 'Cusco', '5 días', 'Sí se puede', #foto, 'Llevar abrigo', @, @, @, NULL), (#meta2, #ws, 'Quitada', 'IDEA', NULL, 'PEN', NULL, NULL, NULL, NULL, NULL, 0, NULL, NULL, NULL, NULL, NULL, NULL, @, @, @);
                INSERT INTO goal_places (id, workspace_id, goal_id, name, note, estimated_cost, visited, sort_order, created_at, updated_at, deleted_at)
                  VALUES (#picchu, #ws, #cusco, 'Machu Picchu', 'Temprano', 250, true, 1, @, @, NULL), (#lugar2, #ws, #cusco, 'Quitado', NULL, NULL, false, 0, @, @, @);
                INSERT INTO goal_items (id, workspace_id, goal_id, name, amount, sort_order, created_at, updated_at, deleted_at)
                  VALUES (#pasaje, #ws, #cusco, 'Pasaje', 400, 1, @, @, NULL), (#rubro2, #ws, #cusco, 'Quitado', 0, 0, @, @, @);
                INSERT INTO savings_contributions (id, workspace_id, goal_id, date, amount, transaction_id, note, created_by, created_at, deleted_at)
                  VALUES (#aporte, #ws, #cusco, '2026-12-02', 375.20, #cambio, 'Primer aporte', #autor, @, NULL), (#aporte2, #ws, #cusco, '2026-12-03', -1, NULL, NULL, #autor, @, @);
                INSERT INTO budgets (id, workspace_id, category_id, month, limit_amount, created_at, updated_at) VALUES (#tope, #ws, #comida, '2026-12-01', 700, @, @);
                """;
        ids.clear();
        ids.put("ws", space);
        ids.put("autor", author);
        int[] second = {0};
        String ready = Pattern.compile("#(\\w+)").matcher(script).replaceAll(m -> "'" + ids.computeIfAbsent(m.group(1), n -> UUID.randomUUID().toString()) + "'");
        ready = Pattern.compile("@").matcher(ready).replaceAll(m -> "timestamptz '2026-12-01 10:00:00.123456+00' + interval '" + second[0]++ + " seconds'");
        ready = ready.replaceAll("'(rule:|installment-\\w+:)' \\|\\| '([0-9a-f-]+)'(?: \\|\\| '(:[0-9W-]+)')?", "'$1$2$3'").replace("null'", "'");
        for (String statement : ready.split(";\\n")) {
            if (!statement.isBlank()) {
                sql(statement);
            }
        }
    }

    /** Cambia cada id por el orden en que aparece: así dos espacios iguales dan el mismo texto. */
    private static List<String> withoutIds(String file) {
        Map<String, String> seen = new HashMap<>();
        Matcher matcher = UUIDS.matcher(file);
        return Arrays.stream(matcher.replaceAll(m -> seen.computeIfAbsent(m.group(), id -> "id" + seen.size())).split("\n")).skip(1).toList();
    }

    private static Set<String> ids(String file) {
        return UUIDS.matcher(file).results().map(m -> m.group()).collect(Collectors.toSet());
    }

    @Test
    void lo_que_se_carga_es_lo_que_habia_en_un_espacio_nuevo_y_a_nombre_de_quien_carga() {
        sql("INSERT INTO memberships (user_id, workspace_id, role) VALUES ('" + beto.id() + "', '" + ana.space() + "', 'EDITOR')");
        fill(ana.space(), beto.id());
        String file = download(ana, ana.space());
        // La prueba no sirve si a los datos les falta alguna columna
        for (BackupTable table : BackupTable.values()) {
            String rows = file.lines().filter(line -> line.startsWith("{\"table\":\"" + table.table() + "\"")).collect(Collectors.joining());
            assertThat(table.columns()).as(table.table()).allSatisfy(column -> assertThat(rows).contains("\"" + column + "\":"));
        }

        String space = restored(ana, file, Map.of());

        String again = download(ana, space);
        assertThat(ids(again)).doesNotContainAnyElementsOf(ids(file));
        List<String> before = new ArrayList<>(withoutIds(file.replace("\"idempotency_key\":\"clave-del-cliente\",", "")));
        assertThat(withoutIds(again)).isEqualTo(before);
        assertThat(count("asset_contents", "workspace_id = '" + space + "' AND content = (SELECT content FROM asset_contents WHERE asset_id = '" + ids.get("foto") + "')")).isOne();
        assertThat(count("transactions", "workspace_id = '" + space + "' AND created_by = '" + ana.id() + "'")).isEqualTo(6);
        assertThat(count("savings_contributions", "workspace_id = '" + space + "' AND created_by = '" + ana.id() + "'")).isEqualTo(2);
        assertThat(count("transactions t JOIN recurring_rules r ON r.workspace_id = t.workspace_id",
                "t.workspace_id = '" + space + "' AND t.idempotency_key = 'rule:' || r.id || ':2026-12'")).isOne();
        assertThat(count("memberships", "workspace_id = '" + space + "'")).isOne();
        // El original sigue igual
        assertThat(download(ana, ana.space()).lines().skip(1)).containsExactlyElementsOf(file.lines().skip(1).toList());
    }

    @Test
    void el_espacio_cargado_funciona_en_la_aplicacion() {
        fill(ana.space(), ana.id());
        String space = restored(ana, download(ana, ana.space()), Map.of("name", "Casa (copia)"));
        assertThat(spaces(ana)).anySatisfy(s -> assertThat(s).containsEntry("id", space).containsEntry("name", "Casa (copia)")
                .containsEntry("role", "OWNER").doesNotContainKey("deletionAt"));
        for (String path : List.of("/accounts", "/accounts/balances", "/transactions", "/categories", "/recurring-rules", "/installment-plans",
                "/savings/goals", "/savings/summary", "/projects", "/budgets?month=2026-12", "/reports/monthly?from=2026-12-01&to=2026-12-31", "/audit-log")) {
            String original = body(ana.space(), path);
            String copy = body(space, path);
            if (path.equals("/accounts/balances") || path.startsWith("/reports")) {
                assertThat(UUIDS.matcher(copy).replaceAll("")).as(path).isEqualTo(UUIDS.matcher(original).replaceAll(""));
            }
        }
        assertThat(body(space, "/audit-log")).contains("\"RESTORE\"", "Casa (copia)");
    }

    private String body(String space, String path) {
        return call(ana, space, HttpMethod.GET, path).exchange().expectStatus().isOk().expectBody(String.class).returnResult().getResponseBody();
    }

    /** Las copias descargadas antes de la V17 no traen esa columna. */
    @Test
    void una_copia_de_antes_se_sigue_cargando() {
        fill(ana.space(), ana.id());
        String file = download(ana, ana.space());
        String older = file.replaceAll("\"interest_transaction_id\":(\"[0-9a-f-]+\"|null),?", "");
        assertThat(older).isNotEqualTo(file).doesNotContain("interest_transaction_id");
        String space = restored(ana, older, Map.of());
        assertThat(count("installments", "workspace_id = '" + space + "' AND status = 'PAID' AND interest_transaction_id IS NULL")).isOne();
    }

    @Test
    void sustituir_deja_el_anterior_por_eliminarse_y_se_puede_recuperar() {
        String file = download(ana, ana.space());
        String space = restored(ana, file, Map.of("replaceWorkspaceId", ana.space(), "password", PASSWORD));
        assertThat(spaces(ana)).hasSize(2)
                .anySatisfy(s -> assertThat(s).containsEntry("id", ana.space()).containsEntry("deletionReason", "SPACE"))
                .anySatisfy(s -> assertThat(s).containsEntry("id", space).doesNotContainKey("deletionAt"));
        call(ana, null, HttpMethod.DELETE, "/workspaces/" + ana.space() + "/deletion").exchange().expectStatus().isOk();
        assertThat(spaces(ana)).noneMatch(s -> s.containsKey("deletionAt"));
    }

    @Test
    void sustituir_pide_la_contrasena_y_ser_el_dueno() {
        String file = download(ana, ana.space());
        sql("INSERT INTO memberships (user_id, workspace_id, role) VALUES ('" + ana.id() + "', '" + beto.space() + "', 'EDITOR')");
        rejected(restore(ana, file, Map.of("replaceWorkspaceId", ana.space())), 400, "VALIDATION_ERROR");
        rejected(restore(ana, file, Map.of("replaceWorkspaceId", ana.space(), "password", "OtraClave2026")), 422, "CURRENT_PASSWORD_INCORRECT");
        rejected(restore(ana, file, Map.of("replaceWorkspaceId", beto.space(), "password", PASSWORD)), 403, "ROLE_INSUFFICIENT");
        rejected(restore(beto, file, Map.of("replaceWorkspaceId", ana.space(), "password", PASSWORD)), 403, "NOT_A_MEMBER");
        rejected(restore(ana, file, Map.of("replaceWorkspaceId", "no-es-un-id", "password", PASSWORD)), 400, "VALIDATION_ERROR");
        assertThat(spaces(ana)).hasSize(2).noneMatch(s -> s.containsKey("deletionAt"));
        assertThat(spaces(beto)).hasSize(1);
    }

    @Test
    void solo_el_dueno_la_descarga_y_quien_no_tiene_espacios_puede_cargarla() {
        sql("INSERT INTO memberships (user_id, workspace_id, role) VALUES ('" + beto.id() + "', '" + ana.space() + "', 'EDITOR')");
        rejected(call(beto, ana.space(), HttpMethod.GET, "/backups").exchange(), 403, "ROLE_INSUFFICIENT");
        call(null, ana.space(), HttpMethod.GET, "/backups").exchange().expectStatus().isUnauthorized();
        call(null, null, HttpMethod.POST, "/backups/restore").exchange().expectStatus().isUnauthorized();
        rejected(restore(ana, null, Map.of("name", "Sin archivo")), 400, "VALIDATION_ERROR");
        String file = download(ana, ana.space());
        sql("DELETE FROM memberships WHERE user_id = '" + beto.id() + "'");
        String space = restored(beto, file, Map.of());
        assertThat(spaces(beto)).singleElement().satisfies(s -> assertThat(s).containsEntry("id", space).containsEntry("role", "OWNER"));
    }

    @Test
    void quien_pidio_eliminar_su_cuenta_puede_descargarla_pero_no_cargarla() {
        String email = db.sql("SELECT email FROM users WHERE id = '" + ana.id() + "'").map(row -> row.get("email", String.class)).one().block();
        call(ana, null, HttpMethod.POST, "/me/deletion").contentType(MediaType.APPLICATION_JSON).bodyValue(Map.of("password", PASSWORD)).exchange().expectStatus().isOk();
        String token = (String) object(call(null, null, HttpMethod.POST, "/auth/login").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("email", email, "password", PASSWORD)).exchange()).get("accessToken");
        Person leaving = new Person(ana.id(), token, ana.space());
        String file = download(leaving, ana.space());
        rejected(restore(leaving, file, Map.of()), 403, "ACCOUNT_LEAVING");
    }

    @Test
    void el_archivo_lleva_el_nombre_del_espacio_y_su_resumen() {
        fill(ana.space(), ana.id());
        sql("UPDATE workspaces SET name = '¡Mi Año \"nuevo\"!' WHERE id = '" + ana.space() + "'");
        call(ana, ana.space(), HttpMethod.GET, "/backups").exchange().expectHeader()
                .valueMatches("Content-Disposition", "attachment; filename=\"copia-mi-ano-nuevo-\\d{4}-\\d\\d-\\d\\d\\.finanzas\"")
                .expectBody().returnResult();
        assertThat(download(ana, ana.space()).lines().findFirst().orElseThrow())
                .contains("\"name\":\"¡Mi Año \\\"nuevo\\\"!\"", "\"accounts\":4", "\"transactions\":4", "\"goals\":1", "\"projects\":1", "\"recurringRules\":1", "\"installmentPlans\":1");
    }

    @Test
    void la_misma_copia_se_carga_varias_veces() {
        fill(ana.space(), ana.id());
        // Más de las que se guardan de una vez, y la madre es la última que se creó
        sql("INSERT INTO categories (workspace_id, parent_id, name, kind, created_at) SELECT '" + ana.space() + "', '" + ids.get("comida")
                + "', 'Sub ' || n, 'EXPENSE', '2020-01-01' FROM generate_series(1, 450) n");
        String file = download(ana, ana.space());
        String first = restored(ana, file, Map.of());
        String second = restored(ana, file, Map.of());
        assertThat(count("categories", "workspace_id = '" + first + "'")).isEqualTo(453);
        assertThat(count("categories", "workspace_id = '" + second + "'")).isEqualTo(453);
    }

    @Test
    void cabe_la_foto_mas_grande_que_se_admite() {
        fill(ana.space(), ana.id());
        sql("UPDATE asset_contents SET content = decode(repeat('ff', 5 * 1024 * 1024), 'hex') WHERE asset_id = '" + ids.get("foto") + "'");
        String space = restored(ana, download(ana, ana.space()), Map.of());
        assertThat(count("asset_contents", "workspace_id = '" + space + "' AND length(content) = 5 * 1024 * 1024")).isOne();
    }

    @Test
    void un_archivo_que_pasa_del_tope_se_rechaza() {
        rejected(restore(ana, "x\n".repeat(11 * 1024 * 1024), Map.of()), 422, "FILE_TOO_LARGE");
    }

    @Test
    void no_deja_el_archivo_en_el_servidor() throws IOException {
        download(ana, ana.space());
        Set<Path> before = temporary();
        download(ana, ana.space());
        assertThat(temporary()).isSubsetOf(before);
    }

    private static Set<Path> temporary() throws IOException {
        try (var files = Files.list(Downloads.directory())) {
            return new HashSet<>(files.toList());
        }
    }

    /** Cambia algo del archivo: o se carga entero o no queda nada. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
        "`\"format\":\"finanzas-backup\"` | `\"format\":\"otra\"`", "`\"version\":1` | `\"version\":2`", "`{\"end\":` | `{\"fin\":`",
        "`{\"end\":` | `{\"end\":1`", "`\"table\":\"budgets\"` | `\"table\":\"users\"`", "`\"limit_amount\":` | `\"workspace_id\":`",
        "`\"limit_amount\":700.00` | `\"limit_amount\":\"NaN\"`", "`\"limit_amount\":700.00` | `\"limit_amount\":1e999999`", "`\"limit_amount\":700.00` | `\"limit_amount\":-700`",
        "`https://banco.example.com` | `javascript://banco.example.com`", "`\"currency\":\"USD\"` | `\"currency\":\"ZZZ\"`",
        "`\"date\":\"2026-12-02\"` | `\"date\":\"infinity\"`", "`\"mime\":\"image/png\"` | `\"mime\":\"text/html\"`", "`\"name\":\"Visa\"` | `\"name\":\" \"`",
        "`\"name\":\"Visa\"` | `\"name\":\"Vi\\u0000sa\"`", "`\"archived\":false` | `\"archived\":\"sí\"`", "`{\"table\":\"accounts\"` | `[\"accounts\"`",
        "`\"type\":\"CASH\"` | `\"type\":\"CUSTOM\"`", "`\"installments_count\":3` | `\"installments_count\":32767`", "`\"installments_count\":3` | `\"installments_count\":2.5`",
        "`\"annual_rate\":0.25` | `\"annual_rate\":11`", "`\"principal_amount\":600.00` | `\"principal_amount\":0.02`", "`\"number\":2` | `\"number\":4`",
        "`\"number\":2` | `\"number\":0`"})
    void una_copia_que_no_vale_se_rechaza_entera(String good, String bad) {
        fill(ana.space(), ana.id());
        String file = download(ana, ana.space());
        assertThat(file).contains(good);
        long before = count("workspaces", "true");
        rejected(restore(ana, file.replaceFirst(Pattern.quote(good), Matcher.quoteReplacement(bad)), Map.of("replaceWorkspaceId", ana.space(), "password", PASSWORD)),
                422, "BACKUP_INVALID");
        assertThat(count("workspaces", "true")).isEqualTo(before);
        assertThat(spaces(ana)).hasSize(1).noneMatch(s -> s.containsKey("deletionAt"));
    }

    /** Es lo que más ocupa: con un correo inventado nadie debe poder llenar la base. Lo demás se usa sin confirmar. */
    @Test
    void los_archivos_exigen_el_correo_confirmado_y_lo_demas_no() {
        fill(ana.space(), ana.id());
        String file = download(ana, ana.space());
        sql("UPDATE users SET email_verified_at = NULL WHERE id = '" + ana.id() + "'");
        rejected(restore(ana, file, Map.of()), 403, "EMAIL_NOT_VERIFIED");
        rejected(upload("/imports", "fecha,monto,cuenta\n2026-12-01,5,Efectivo".getBytes(StandardCharsets.UTF_8)), 403, "EMAIL_NOT_VERIFIED");
        rejected(upload(cover(), PNG), 403, "EMAIL_NOT_VERIFIED");
        rejected(call(ana, ana.space(), HttpMethod.GET, "/backups").exchange(), 403, "EMAIL_NOT_VERIFIED");
        rejected(call(ana, ana.space(), HttpMethod.GET, "/reports/export.csv").exchange(), 403, "EMAIL_NOT_VERIFIED");
        call(ana, ana.space(), HttpMethod.GET, "/savings/goals").exchange().expectStatus().isOk();
        call(ana, ana.space(), HttpMethod.GET, "/transactions").exchange().expectStatus().isOk();
        // Quien ya se va siempre puede llevarse sus datos
        sql("UPDATE users SET deletion_at = now() + interval '5 days' WHERE id = '" + ana.id() + "'");
        download(ana, ana.space());
    }

    @Test
    void las_fotos_tienen_un_tope_por_espacio_y_se_van_con_su_meta() {
        fill(ana.space(), ana.id());
        String others = "workspace_id = '" + ana.space() + "' AND kind = 'GOAL_COVER'";
        sql("INSERT INTO assets (id, workspace_id, kind, mime, size_bytes, created_at) VALUES ('" + UUID.randomUUID() + "', '" + ana.space()
                + "', 'GOAL_COVER', 'image/png', " + 100 * 1024 * 1024 + ", now())");
        rejected(upload(cover(), PNG), 422, "FILE_TOO_LARGE");
        sql("DELETE FROM assets WHERE size_bytes > 50000000 AND " + others);
        upload(cover(), PNG).expectStatus().isOk();
        assertThat(count("assets", others)).isOne();
        call(ana, ana.space(), HttpMethod.DELETE, "/savings/goals/" + ids.get("cusco")).exchange().expectStatus().isNoContent();
        assertThat(count("assets", others)).isZero();
        restored(ana, download(ana, ana.space()), Map.of());
    }

    @Test
    void lo_aportado_en_un_mes_sale_por_meta_sin_lo_borrado() {
        fill(ana.space(), ana.id());
        call(ana, ana.space(), HttpMethod.GET, "/savings/contributions/totals?month=2026-12").exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].goalId").isEqualTo(ids.get("cusco"))
                .jsonPath("$[0].amount").isEqualTo(375.20);
        call(ana, ana.space(), HttpMethod.GET, "/savings/contributions/totals?month=2026-11").exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.length()").isEqualTo(0);
        rejected(call(ana, ana.space(), HttpMethod.GET, "/savings/contributions/totals?month=hoy").exchange(), 400, "VALIDATION_ERROR");
        rejected(call(beto, ana.space(), HttpMethod.GET, "/savings/contributions/totals?month=2026-12").exchange(), 403, "NOT_A_MEMBER");
    }

    /** El servidor se duerme a menudo: el límite del día no puede volver a cero. */
    @Test
    void las_copias_cargadas_se_recuerdan_en_la_base() throws Exception {
        String mine = "limiter = 'copias-cargadas' AND uses = 1 AND key_hash = encode(sha256('" + ana.id() + "'::bytea), 'hex')";
        fill(ana.space(), ana.id());
        restored(ana, download(ana, ana.space()), Map.of());
        for (int i = 0; i < 50 && count("usage_counters", mine) == 0; i++) {
            Thread.sleep(100);   // se guarda en segundo plano
        }
        assertThat(count("usage_counters", mine)).isOne();
    }

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

    private String cover() {
        return "/savings/goals/" + ids.get("cusco") + "/cover";
    }

    private WebTestClient.ResponseSpec upload(String path, byte[] content) {
        MultipartBodyBuilder form = new MultipartBodyBuilder();
        form.part("file", new ByteArrayResource(content)).filename("archivo");
        return call(ana, ana.space(), HttpMethod.POST, path).bodyValue(form.build()).exchange();
    }

    @Test
    void tampoco_vale_cortada_vacia_ni_de_otro_programa() {
        fill(ana.space(), ana.id());
        String file = download(ana, ana.space());
        int last = file.lastIndexOf("{\"end\"");
        for (String bad : List.of("", "hola", "fecha,monto\n1,2", file.substring(0, last), file.substring(0, file.length() / 2), file + "{\"table\":\"budgets\",\"row\":{}}\n",
                "x".repeat(9 * 1024 * 1024), file.substring(0, last - 1).replaceFirst("\n[^\n]*$", "\n") + file.substring(last))) {
            rejected(restore(ana, bad, Map.of()), 422, "BACKUP_INVALID");
        }
        assertThat(spaces(ana)).hasSize(1);
    }

    @Test
    void toda_tabla_y_columna_de_la_base_esta_en_la_copia_o_se_dejo_fuera_a_proposito() {
        Set<String> missing = new HashSet<>();
        Map<String, Set<String>> copied = Arrays.stream(BackupTable.values()).collect(Collectors.toMap(BackupTable::table, t -> Set.copyOf(t.columns())));
        db.sql("SELECT table_name, column_name FROM information_schema.columns WHERE table_schema = 'public'")
                .map(row -> List.of(row.get("table_name", String.class), row.get("column_name", String.class))).all().toStream()
                .filter(c -> !OTHER_TABLES.contains(c.get(0)) && !NOT_COPIED.contains(c.get(1)) && !NOT_COPIED.contains(c.get(0) + "." + c.get(1)))
                .filter(c -> !copied.getOrDefault(c.get(0), Set.of()).contains(c.get(1)))
                .forEach(c -> missing.add(c.get(0) + "." + c.get(1)));
        assertThat(missing).isEmpty();
    }

    @Test
    void los_nombres_tienen_el_mismo_tope_que_en_la_aplicacion() {
        fill(ana.space(), ana.id());
        String file = download(ana, ana.space());
        for (String name : List.of("\"name\":\"Visa\"", "\"name\":\"Luz\"", "\"name\":\"Mercado\"", "\"description\":\"Horno\"")) {
            assertThat(file).contains(name);
            rejected(restore(ana, file.replace(name, name.substring(0, name.length() - 1) + "x".repeat(150) + "\""), Map.of()), 422, "BACKUP_INVALID");
        }
    }

    @Test
    void no_se_cargan_mas_fijos_ni_planes_de_los_que_admite_un_espacio() {
        fill(ana.space(), ana.id());
        String file = download(ana, ana.space());
        String rule = file.lines().filter(line -> line.contains("\"Luz\"")).findFirst().orElseThrow();
        String many = java.util.stream.IntStream.range(0, 200).mapToObj(i -> rule.replace(ids.get("regla"), UUID.randomUUID().toString())).collect(Collectors.joining("\n"));
        rejected(restore(ana, file.replace(rule, rule + "\n" + many), Map.of()), 422, "BACKUP_INVALID");
    }

    /** Una fecha escrita a mano generaría siglos de movimientos; y si la copia es vieja de verdad, no se pierde el fijo. */
    @Test
    void un_fijo_con_anos_de_atraso_entra_en_pausa() {
        fill(ana.space(), ana.id());
        String file = download(ana, ana.space()).replace("\"next_run\":\"2027-01-05\"", "\"next_run\":\"1900-01-05\"");
        assertThat(file).contains("1900-01-05");
        String space = restored(ana, file, Map.of());
        assertThat(count("recurring_rules", "workspace_id = '" + space + "' AND name = 'Luz' AND NOT active")).isOne();
    }

    @Test
    void nadie_pasa_de_20_espacios_ni_creando_ni_cargando() {
        String file = download(ana, ana.space());
        for (int i = 2; i <= 20; i++) {
            object(call(ana, null, HttpMethod.POST, "/workspaces").contentType(MediaType.APPLICATION_JSON).bodyValue(Map.of("name", "E" + i, "baseCurrency", "PEN", "timezone", "America/Lima")).exchange());
        }
        rejected(call(ana, null, HttpMethod.POST, "/workspaces").contentType(MediaType.APPLICATION_JSON).bodyValue(Map.of("name", "E21", "baseCurrency", "PEN", "timezone", "America/Lima")).exchange(), 422, "TOO_MANY_WORKSPACES");
        rejected(restore(ana, file, Map.of()), 422, "TOO_MANY_WORKSPACES");
        assertThat(spaces(ana)).hasSize(20);
        restored(ana, file, Map.of("replaceWorkspaceId", ana.space(), "password", PASSWORD));   // el que sale deja su sitio
    }

    @Test
    void cinco_cargas_al_dia() {
        String file = download(ana, ana.space());
        for (int i = 0; i < 5; i++) {
            restored(ana, file, Map.of());
        }
        rejected(restore(ana, file, Map.of()), 429, "AUTH_TOO_MANY_ATTEMPTS");
        restored(beto, file, Map.of());
    }
}
