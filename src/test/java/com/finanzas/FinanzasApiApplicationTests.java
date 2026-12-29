package com.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.TreeSet;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.result.method.annotation.RequestMappingHandlerMapping;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import com.finanzas.support.PostgresDatabase;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Arranca la aplicación entera contra un PostgreSQL temporal (nunca la base de desarrollo) y comprueba lo que solo se ve
 * así: que las rutas son las del contrato, y las cabeceras y límites que pone el servidor.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {"app.rate-limit.max-registrations=1000", "app.recurring.job-enabled=false",
        "app.cleanup.job-enabled=false", "app.mail.enabled=false", "app.frontend-url=https://finanzas.ejemplo.pe", "app.rate-limit.max-requests=3"})
class FinanzasApiApplicationTests {

    private static final String API = "/api/v1";
    private static final Set<String> HTTP_METHODS = Set.of("get", "post", "put", "delete", "patch");

    @LocalServerPort
    private int port;

    @Autowired
    private RequestMappingHandlerMapping requestMappingHandlerMapping;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresDatabase.configure(registry);
    }

    private WebTestClient client() {
        return WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void las_rutas_son_exactamente_las_del_contrato() {
        Set<String> implemented = new TreeSet<>();
        requestMappingHandlerMapping.getHandlerMethods().forEach((info, method) -> {
            if (method.getBeanType().getName().startsWith("com.finanzas.")) {
                info.getPatternsCondition().getPatterns().forEach(path -> info.getMethodsCondition().getMethods()
                        .forEach(verb -> implemented.add(verb.name() + " " + path.getPatternString())));
            }
        });
        assertThat(implemented).isEqualTo(contract());
    }

    @SuppressWarnings("unchecked")
    private static Set<String> contract() {
        Set<String> operations = new TreeSet<>();
        LoaderOptions options = new LoaderOptions();
        options.setMaxAliasesForCollections(10_000);
        Map<String, Object> document = new Yaml(options).load(FinanzasApiApplicationTests.class.getResourceAsStream("/static/openapi.yaml"));
        ((Map<String, Map<String, Object>>) document.get("paths")).forEach((path, verbs) -> verbs.keySet().stream()
                .filter(HTTP_METHODS::contains)
                .forEach(verb -> operations.add(verb.toUpperCase(Locale.ROOT) + " " + API + path)));
        return operations;
    }

    @Test
    void solo_el_frontend_puede_llamar_desde_un_navegador() {
        client().options().uri(API + "/transactions").header("Origin", "https://finanzas.ejemplo.pe")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "authorization,x-workspace-id,idempotency-key").exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("Access-Control-Allow-Origin", "https://finanzas.ejemplo.pe");
        client().options().uri(API + "/transactions").header("Origin", "https://otra.pe")
                .header("Access-Control-Request-Method", "POST").exchange()
                .expectStatus().isForbidden()
                .expectHeader().doesNotExist("Access-Control-Allow-Origin");
    }

    @Test
    void la_web_puede_preguntar_si_el_servidor_ya_desperto() {
        client().get().uri("/actuator/health/liveness").header("Origin", "https://finanzas.ejemplo.pe").exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("Access-Control-Allow-Origin", "https://finanzas.ejemplo.pe");
        client().get().uri("/actuator/health/liveness").header("Origin", "https://otra.pe").exchange()
                .expectStatus().isForbidden();
    }

    @Test
    void envia_las_cabeceras_de_seguridad_y_no_expone_la_operacion_interna() {
        client().get().uri("/actuator/health").exchange().expectStatus().isUnauthorized();   // consulta la base: la despertaría cualquiera
        client().get().uri("/actuator/health/readiness").exchange().expectStatus().isOk()
                .expectHeader().valueEquals("X-Content-Type-Options", "nosniff")
                .expectHeader().valueEquals("X-Frame-Options", "DENY")
                .expectHeader().valueEquals("Referrer-Policy", "no-referrer");
        for (String path : new String[] {"info", "env", "prometheus", "metrics"}) {
            client().get().uri("/actuator/" + path).exchange().expectStatus().isUnauthorized();
        }
    }

    @Test
    void pasado_el_limite_responde_429_y_el_navegador_puede_leerlo() {
        for (int i = 0; i < 3; i++) {
            decline().expectStatus().isNotFound();
        }
        client().post().uri(URI.create("http://localhost:" + port + API + "/invitations/declin%65")).contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"token\":\"no-existe\"}").exchange().expectStatus().isEqualTo(429);
        decline().expectStatus().isEqualTo(429)
                .expectHeader().exists("Retry-After")
                .expectHeader().valueEquals("Access-Control-Allow-Origin", "https://finanzas.ejemplo.pe")
                .expectBody().jsonPath("$.code").isEqualTo("AUTH_TOO_MANY_ATTEMPTS");
    }

    private WebTestClient.ResponseSpec decline() {
        return client().post().uri(API + "/invitations/decline").header("Origin", "https://finanzas.ejemplo.pe")
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"token\":\"no-existe\"}").exchange();
    }

    private static final String UNKNOWN_TOKEN = "{\"refreshToken\":\"no-existe\"}";

    /** Los tres caminos de un error: la seguridad, un campo con un valor imposible y una regla del dominio. */
    @Test
    void los_errores_salen_en_el_idioma_que_pide_la_peticion() {
        String tooLong = "{\"refreshToken\":\"" + "x".repeat(300) + "\"}";
        for (String spanish : new String[] {"es-PE", "fr", "%%%"}) {
            me(spanish).jsonPath("$.detail").isEqualTo("El token falta, venció o no es válido");
            refresh(spanish, tooLong, 400).jsonPath("$.errors[0].message").isEqualTo("El largo debe estar entre 0 y 200");
            refresh(spanish, UNKNOWN_TOKEN, 401).jsonPath("$.detail").isEqualTo("El refresh token es inválido, venció o ya se usó");
        }
        me("en-US,en;q=0.9,es;q=0.8").jsonPath("$.detail").isEqualTo("The token is missing, expired or not valid");
        refresh("en", tooLong, 400).jsonPath("$.errors[0].message").isEqualTo("Must be between 0 and 200 characters long");
        refresh("en", UNKNOWN_TOKEN, 401).jsonPath("$.detail").isEqualTo("The refresh token isn’t valid, expired or was already used")
                .jsonPath("$.code").isEqualTo("AUTH_REFRESH_INVALID");
    }

    private WebTestClient.BodyContentSpec me(String language) {
        return client().get().uri(API + "/me").header("Accept-Language", language).exchange().expectStatus().isUnauthorized().expectBody();
    }

    private WebTestClient.BodyContentSpec refresh(String language, String body, int status) {
        return client().post().uri(API + "/auth/refresh").header("Accept-Language", language).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body).exchange().expectStatus().isEqualTo(status).expectBody();
    }
}
