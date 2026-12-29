package com.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.support.PostgresDatabase;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Cuotas dentro del pago de la tarjeta, por HTTP y con PostgreSQL: saldos, copias antiguas y qué pasa al borrar el pago. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {"app.rate-limit.max-registrations=1000", "app.recurring.job-enabled=false",
        "app.cleanup.job-enabled=false", "app.mail.enabled=false", "app.identity.email-verification=false"})
class MarkInstallmentTest {

    @LocalServerPort
    private int port;

    private String token;
    private String workspace;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresDatabase.configure(registry);
    }

    private WebTestClient.ResponseSpec call(HttpMethod method, String path, Object body) {
        var request = WebTestClient.bindToServer().baseUrl("http://localhost:" + port + "/api/v1").build()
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

    private String plan(String card, int amount, int count) {
        return (String) send(HttpMethod.POST, "/installment-plans", Map.of("cardAccountId", card, "description", "Celular", "principalAmount", amount,
                "installmentsCount", count, "firstDueDate", "2027-01-15")).get("id");
    }

    private List<Map<String, Object>> installments(String plan) {
        return list("/installment-plans").stream().filter(p -> p.get("id").equals(plan))
                .map(p -> (List<Map<String, Object>>) p.get("installments")).findFirst().orElseThrow();
    }

    private Map<String, Object> mark(String plan, int number, Map<String, Object> body) {
        return send(HttpMethod.PUT, "/installment-plans/" + plan + "/installments/" + number + "/paid", body);
    }

    @Test
    void un_pago_de_tarjeta_cubre_varias_cuotas_y_al_borrarlo_vuelven_a_pendientes() {
        String bank = account("Interbank", "SAVINGS");
        String card = account("Bcp", "CREDIT_CARD");
        String phone = plan(card, 300, 3);
        String oven = plan(card, 100, 1);
        String payment = (String) send(HttpMethod.POST, "/transactions", Map.of("type", "TRANSFER", "date", "2026-01-10", "amount", 210,
                "accountId", bank, "toAccountId", card)).get("id");

        assertThat(mark(phone, 1, Map.of("paid", true, "actualAmount", 110, "paymentTransactionId", payment)))
                .containsEntry("status", "PAID").containsEntry("paidSeparately", false).containsEntry("paymentTransactionId", payment);
        mark(oven, 1, Map.of("paid", true, "paymentTransactionId", payment));
        // Del banco sale una sola vez; a la tarjeta le entran 210 y le cargan 10 de interés
        assertThat(balance(bank)).isEqualByComparingTo("790");
        assertThat(balance(card)).isEqualByComparingTo("1200");
        assertThat(list("/installment-plans")).extracting(p -> p.get("status")).containsExactly("ACTIVE", "DONE");

        call(HttpMethod.DELETE, "/transactions/" + payment, null).expectStatus().isNoContent();
        assertThat(installments(phone)).allMatch(i -> i.get("status").equals("PENDING") && !i.containsKey("paidSeparately"));
        assertThat(list("/installment-plans")).extracting(p -> p.get("status")).containsExactly("ACTIVE", "ACTIVE");
        assertThat(balance(card)).isEqualByComparingTo("1000");
    }

    @Test
    void marcar_a_mano_y_desmarcar_deja_los_saldos_igual_y_no_toca_un_pago_propio() {
        String bank = account("Interbank", "SAVINGS");
        String card = account("Bcp", "CREDIT_CARD");
        String phone = plan(card, 300, 3);
        mark(phone, 1, Map.of("paid", true, "actualAmount", 105));
        assertThat(balance(card)).isEqualByComparingTo("995");
        mark(phone, 1, Map.of("paid", false));
        assertThat(balance(card)).isEqualByComparingTo("1000");
        assertThat(balance(bank)).isEqualByComparingTo("1000");
        mark(phone, 1, Map.of("paid", true, "actualAmount", 105));   // y otra vez

        assertThat(send(HttpMethod.POST, "/installment-plans/" + phone + "/installments/2/pay", Map.of("fromAccountId", bank, "actualAmount", 100)))
                .containsEntry("paidSeparately", true);
        call(HttpMethod.PUT, "/installment-plans/" + phone + "/installments/2/paid", Map.of("paid", false)).expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.code").isEqualTo("INSTALLMENT_PAID_SEPARATELY");
        call(HttpMethod.PUT, "/installment-plans/" + phone + "/installments/3/paid", Map.of()).expectStatus().isBadRequest();
    }
}
