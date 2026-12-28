package com.finanzas.bootstrap;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/**
 * Con el perfil {@code prod}, el servidor no arranca si falta un valor o si alguno es de desarrollo. Corre antes que nada más, y
 * dice todo lo que falta de una vez.
 */
class ProductionSettings implements EnvironmentPostProcessor, Ordered {

    private static final List<String> REQUIRED = List.of("DB_HOST", "DB_NAME", "DB_USER", "DB_PASSWORD", "DB_MIGRATION_USER",
            "DB_MIGRATION_PASSWORD", "DB_SSL_MODE", "FRONTEND_URL", "TRUSTED_PROXIES", "MAIL_FROM", "JWT_PRIVATE_KEY_LOCATION", "JWT_PUBLIC_KEY_LOCATION");
    private static final int MAX_REGISTRATIONS = 100;

    /** Después de leer application.yaml y sus perfiles. */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (environment.acceptsProfiles(Profiles.of("prod"))) {
            List<String> problems = problems(environment);
            if (!problems.isEmpty()) {
                throw new IllegalStateException("La configuración de producción no está lista:\n - " + String.join("\n - ", problems));
            }
        }
    }

    static List<String> problems(Environment env) {
        List<String> problems = new ArrayList<>();
        boolean smtp = !"brevo".equals(env.getProperty("MAIL_PROVIDER"));
        Stream.concat(REQUIRED.stream(), Stream.of(smtp ? "MAIL_HOST" : "MAIL_API_KEY")).filter(name -> value(env, name).isEmpty())
                .forEach(name -> problems.add("Falta " + name));
        if (!problems.isEmpty()) {
            return problems;
        }
        if (value(env, "DB_USER").equals(value(env, "DB_MIGRATION_USER"))) {
            problems.add("DB_USER y DB_MIGRATION_USER deben ser distintos: el del API no puede cambiar las tablas (db/usuarios.sql)");
        }
        if (Stream.of("DB_PASSWORD", "DB_MIGRATION_PASSWORD").map(name -> value(env, name)).anyMatch("finanzas"::equals)) {
            problems.add("La contraseña de la base es la de desarrollo");
        }
        if (!value(env, "DB_SSL_MODE").equals("verify-full") && !(value(env, "DB_SSL_MODE").equals("disable") && isInternal(value(env, "DB_HOST")))) {
            problems.add("DB_SSL_MODE debe ser verify-full; disable solo si la base está en la misma red de Docker");
        }
        if (!isSafe(value(env, "FRONTEND_URL"))) {
            problems.add("FRONTEND_URL debe empezar por https:// (o ser http://localhost)");
        }
        if (!value(env, "TRUSTED_PROXIES").matches("[0-9]")) {
            problems.add("TRUSTED_PROXIES debe ser un número de 0 a 9");
        }
        if (smtp && !isInternal(value(env, "MAIL_HOST")) && !is(env, "MAIL_STARTTLS", true)) {
            problems.add("MAIL_STARTTLS debe ser true: la clave del correo no puede viajar sin cifrar");
        }
        if (is(env, "app.mail.enabled", false) || is(env, "app.identity.email-verification", false)) {
            problems.add("El correo y su confirmación no se pueden desactivar: los enlaces quedarían en el log");
        }
        if (is(env, "app.identity.jwt-generate-keys-if-missing", true)) {
            problems.add("Las claves JWT no se pueden generar solas: cada reinicio cerraría todas las sesiones");
        }
        if (env.getProperty("app.rate-limit.max-registrations", Integer.class, 0) > MAX_REGISTRATIONS) {
            problems.add("RATE_LIMIT_MAX_REGISTRATIONS es de pruebas: quítala");
        }
        return problems;
    }

    private static String value(Environment env, String name) {
        return env.getProperty(name, "").strip();
    }

    private static boolean is(Environment env, String name, boolean expected) {
        return env.getProperty(name, Boolean.class, !expected) == expected;
    }

    /** El nombre de otro contenedor no lleva puntos. */
    private static boolean isInternal(String host) {
        return !host.contains(".") && !host.contains(":");
    }

    private static boolean isSafe(String url) {
        try {
            URI uri = URI.create(url);
            return "https".equals(uri.getScheme()) && uri.getHost() != null || "http".equals(uri.getScheme()) && "localhost".equals(uri.getHost());
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
