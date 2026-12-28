package com.finanzas.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

class ProductionSettingsTest {

    private static final String[] READY = {"DB_HOST=db.example.com", "DB_NAME=finanzas", "DB_USER=api", "DB_PASSWORD=a", "DB_MIGRATION_USER=dueno",
        "DB_MIGRATION_PASSWORD=b", "DB_SSL_MODE=verify-full", "FRONTEND_URL=https://finanzas.example.com", "TRUSTED_PROXIES=1", "MAIL_FROM=app@example.com",
        "MAIL_PROVIDER=brevo", "MAIL_API_KEY=clave", "JWT_PRIVATE_KEY_LOCATION=a.pem", "JWT_PUBLIC_KEY_LOCATION=b.pem"};

    /** Con los archivos de configuración de verdad: así también se prueba que el perfil no deje nada de desarrollo. */
    private static StandardEnvironment environment(String profile, String... changes) throws Exception {
        Map<String, Object> values = new HashMap<>();
        for (String[] list : new String[][] {READY, changes}) {
            Arrays.stream(list).map(pair -> pair.split("=", 2)).forEach(pair -> values.put(pair[0], pair[1]));
        }
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().forEach(source -> env.getPropertySources().remove(source.getName()));
        env.getPropertySources().addLast(new MapPropertySource("variables", values));
        for (String file : List.of("application-prod.yaml", "application.yaml")) {
            new YamlPropertySourceLoader().load(file, new ClassPathResource(file)).forEach(env.getPropertySources()::addLast);
        }
        env.setActiveProfiles(profile);
        return env;
    }

    private static List<String> problems(String... changes) throws Exception {
        return ProductionSettings.problems(environment("prod", changes));
    }

    @Test
    void con_todo_puesto_arranca() throws Exception {
        assertThat(problems()).isEmpty();
        // El piloto: todo en la misma red de Docker y la web en localhost
        assertThat(problems("DB_HOST=db", "DB_SSL_MODE=disable", "FRONTEND_URL=http://localhost:8081", "MAIL_PROVIDER=smtp", "MAIL_HOST=correo")).isEmpty();
    }

    @Test
    void sin_un_valor_no_arranca_y_dice_cual() throws Exception {
        for (String pair : READY) {
            String name = pair.split("=")[0];
            if (!name.equals("MAIL_PROVIDER")) {
                assertThat(problems(name + "=")).containsExactly("Falta " + name);
            }
        }
        assertThat(problems("MAIL_PROVIDER=smtp")).containsExactly("Falta MAIL_HOST");
        assertThat(problems("DB_USER=", "FRONTEND_URL= ")).containsExactly("Falta DB_USER", "Falta FRONTEND_URL");
    }

    @Test
    void no_acepta_valores_de_desarrollo() throws Exception {
        String[][] unsafe = {{"DB_USER=dueno"}, {"DB_PASSWORD=finanzas"}, {"DB_SSL_MODE=disable"}, {"DB_SSL_MODE=require"}, {"DB_HOST=db", "DB_SSL_MODE=prefer"},
            {"FRONTEND_URL=http://finanzas.example.com"}, {"FRONTEND_URL=http://localhost.example.com"}, {"FRONTEND_URL=finanzas"}, {"TRUSTED_PROXIES=todos"},
            {"MAIL_PROVIDER=smtp", "MAIL_HOST=smtp.example.com", "MAIL_STARTTLS=false"}, {"RATE_LIMIT_MAX_REGISTRATIONS=1000"},
            {"app.mail.enabled=false"}, {"app.identity.email-verification=false"}, {"app.identity.jwt-generate-keys-if-missing=true"}};
        for (String[] changes : unsafe) {
            assertThat(problems(changes)).as(String.join(" ", changes)).hasSize(1);
        }
    }

    @Test
    void solo_se_comprueba_con_el_perfil_de_produccion() throws Exception {
        ProductionSettings settings = new ProductionSettings();
        settings.postProcessEnvironment(environment("dev", "DB_USER="), new SpringApplication());
        assertThatThrownBy(() -> settings.postProcessEnvironment(environment("prod", "DB_USER="), new SpringApplication()))
                .hasMessageContaining("Falta DB_USER");
    }
}
