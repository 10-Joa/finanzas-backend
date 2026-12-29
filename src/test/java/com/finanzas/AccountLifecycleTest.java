package com.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.support.PostgresDatabase;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Archivar, reactivar y borrar una cuenta con sus movimientos, por HTTP y con PostgreSQL: aquí sí se ve si algo queda a medias. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {"app.rate-limit.max-registrations=1000", "app.recurring.job-enabled=false",
        "app.cleanup.job-enabled=false", "app.mail.enabled=false", "app.identity.email-verification=false"})
class AccountLifecycleTest {

    @LocalServerPort
    private int port;

    private String token;
    private String workspace;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresDatabase.configure(registry);
    }

    private WebTestClient client() {
        return WebTestClient.bindToServer().baseUrl("http://localhost:" + port + "/api/v1").build();
    }

    private WebTestClient.ResponseSpec call(HttpMethod method, String path, Object body) {
        var request = client()
                .method(method).uri(path).contentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (workspace != null) {
            request.header("X-Workspace-Id", workspace);
        }
        return body == null ? request.exchange() : request.bodyValue(body).exchange();
    }

    private Map<String, Object> send(HttpMethod method, String path, Object body) {
        return call(method, path, body).expectStatus().is2xxSuccessful()
                .expectBody(new ParameterizedTypeReference<Map<String, Object>>() { }).returnResult().getResponseBody();
    }

    private List<Map<String, Object>> list(String path) {
        return call(HttpMethod.GET, path, null).expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<List<Map<String, Object>>>() { }).returnResult().getResponseBody();
    }

    private String account(String name, String type) {
        return (String) send(HttpMethod.POST, "/accounts", Map.of("name", name, "type", type, "currency", "PEN", "openingBalance", 1000)).get("id");
    }

    private void transfer(String from, String to, int amount) {
        send(HttpMethod.POST, "/transactions", Map.of("type", "TRANSFER", "date", "2026-01-10", "amount", amount, "accountId", from, "toAccountId", to));
    }

    private BigDecimal balance(String id) {
        return list("/accounts/balances").stream().filter(b -> b.get("accountId").equals(id))
                .map(b -> new BigDecimal(b.get("balance").toString())).findFirst().orElseThrow();
    }

    @BeforeEach
    void register() {
        token = null;
        workspace = null;
        token = (String) send(HttpMethod.POST, "/auth/register", Map.of("name", "Ana", "email", UUID.randomUUID() + "@correo.com",
                "password", "MiClave2026")).get("accessToken");
        workspace = (String) list("/workspaces").getFirst().get("id");
    }

    @Test
    void archivar_reactivar_y_borrar_con_sus_movimientos() {
        String cash = account("Efectivo", "CASH");
        String bank = account("Interbank", "SAVINGS");
        transfer(bank, cash, 200);

        call(HttpMethod.DELETE, "/accounts/" + bank, null).expectStatus().isNoContent();
        assertThat(list("/accounts")).extracting(a -> a.get("name")).containsExactly("Efectivo");
        call(HttpMethod.POST, "/accounts", Map.of("name", "INTERBANK", "type", "SAVINGS", "currency", "PEN")).expectStatus().isEqualTo(422);
        assertThat(send(HttpMethod.POST, "/accounts/" + bank + "/restore", null)).containsEntry("archived", false);
        assertThat(balance(bank)).isEqualByComparingTo("800");

        Map<String, Object> preview = send(HttpMethod.GET, "/accounts/" + bank + "/deletion-preview", null);
        assertThat(preview).containsEntry("transactions", 1);
        assertThat(preview.get("affectedAccounts").toString()).contains("Efectivo", "-200", "PEN");

        call(HttpMethod.DELETE, "/accounts/" + bank + "?withTransactions=true", null).expectStatus().isNoContent();
        assertThat(balance(cash)).isEqualByComparingTo("1000");
        call(HttpMethod.POST, "/accounts/" + bank + "/restore", null).expectStatus().isNotFound();
        assertThat(balance(account("Interbank", "SAVINGS"))).isEqualByComparingTo("1000");
    }

    /** Dos cuentas con el mismo nombre: la base las admite y el CSV las distingue como espera la importación. */
    @Test
    void el_mismo_nombre_con_otro_tipo_y_un_tipo_propio() {
        String type = (String) send(HttpMethod.POST, "/account-types", Map.of("name", "Caja")).get("id");
        call(HttpMethod.POST, "/account-types", Map.of("name", "CAJA")).expectStatus().isEqualTo(422);
        String savings = account("Interbank", "SAVINGS");
        String card = account("Interbank", "CREDIT_CARD");
        Map<String, Object> custom = Map.of("name", "Interbank", "type", "CUSTOM", "customTypeId", type, "currency", "PEN");
        String box = (String) send(HttpMethod.POST, "/accounts", custom).get("id");
        call(HttpMethod.POST, "/accounts", custom).expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("ACCOUNT_NAME_TAKEN");
        assertThat(list("/accounts/balances")).filteredOn(b -> b.get("accountId").equals(box)).first()
                .satisfies(b -> assertThat(b).containsEntry("type", "CUSTOM").containsEntry("customTypeId", type));
        call(HttpMethod.DELETE, "/account-types/" + type, null).expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.code").isEqualTo("ACCOUNT_TYPE_IN_USE");

        transfer(savings, card, 50);
        transfer(box, savings, 20);
        assertThat(csv("es")).contains("Interbank (Cuenta de ahorro PEN)", "Interbank (Tarjeta de crédito PEN)", "Interbank (Caja PEN)");

        // En inglés, y la importación lo entiende entero
        String english = csv("en-US");
        assertThat(english).contains("date,type,status,account", "Transfer,Posted,Interbank (Savings account PEN)", "Interbank (Credit card PEN)",
                "Interbank (Caja PEN)").doesNotContain("Transferencia", "Cuenta de ahorro");
        assertThat(upload(english)).containsEntry("totalRows", 2).containsEntry("errorRows", 0);

        call(HttpMethod.DELETE, "/accounts/" + box + "?withTransactions=true", null).expectStatus().isNoContent();
        call(HttpMethod.DELETE, "/account-types/" + type, null).expectStatus().isNoContent();
        assertThat(list("/account-types")).isEmpty();
        send(HttpMethod.POST, "/account-types", Map.of("name", "Caja"));
    }

    private String csv(String language) {
        return new String(client().get().uri("/reports/export.csv?from=2026-01-01&to=2026-01-31").headers(h -> h.setBearerAuth(token))
                .header("X-Workspace-Id", workspace).header("Accept-Language", language).exchange().expectStatus().isOk()
                .expectBody().returnResult().getResponseBody(), StandardCharsets.UTF_8);
    }

    private Map<String, Object> upload(String csv) {
        MultipartBodyBuilder form = new MultipartBodyBuilder();
        form.part("file", new ByteArrayResource(csv.getBytes(StandardCharsets.UTF_8))).filename("transactions.csv");
        return client().post().uri("/imports").headers(h -> h.setBearerAuth(token)).header("X-Workspace-Id", workspace)
                .bodyValue(form.build()).exchange().expectStatus().isCreated()
                .expectBody(new ParameterizedTypeReference<Map<String, Object>>() { }).returnResult().getResponseBody();
    }

    /** Al borrar los pagos se reabre el plan de cuotas de la propia tarjeta: se rechaza y todo queda como estaba. */
    @Test
    void si_no_se_puede_borrar_del_todo_no_se_borra_nada() {
        String bank = account("Interbank", "SAVINGS");
        String card = account("Crédito BCP", "CREDIT_CARD");
        transfer(bank, card, 50);
        Map<String, Object> plan = new HashMap<>(Map.of("cardAccountId", card, "description", "Laptop", "principalAmount", 300,
                "installmentsCount", 1, "firstDueDate", "2026-02-10", "registerPurchase", false));
        String planId = (String) send(HttpMethod.POST, "/installment-plans", plan).get("id");
        send(HttpMethod.POST, "/installment-plans/" + planId + "/installments/1/pay",
                Map.of("fromAccountId", bank, "actualAmount", 300, "date", "2026-02-10"));
        BigDecimal bankBefore = balance(bank);
        BigDecimal cardBefore = balance(card);

        call(HttpMethod.DELETE, "/accounts/" + card + "?withTransactions=true", null).expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.code").isEqualTo("ACCOUNT_IN_USE");

        assertThat(balance(bank)).isEqualByComparingTo(bankBefore);
        assertThat(balance(card)).isEqualByComparingTo(cardBefore);
        assertThat(send(HttpMethod.GET, "/installment-plans/" + planId, null).toString()).doesNotContain("PENDING");
    }
}
