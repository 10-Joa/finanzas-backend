package com.finanzas.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.shared.domain.Language;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Lee el código: así, un mensaje nuevo sin su traducción hace fallar la prueba y no aparece en español a quien usa la app en inglés. */
class TranslationsTest {

    private static final Path SOURCES = Path.of("src/main/java");
    private static final Path CATALOG = Path.of("src/main/resources/i18n/en.txt");
    /** Textos que no llegan a la persona como mensaje: los correos y el CSV van aparte, y la configuración y las claves JWT fallan al arrancar. */
    private static final Set<String> SKIPPED_FILES = Set.of("SpanishEmails.java", "EnglishEmails.java", "EmailLayout.java", "TransactionCsv.java",
            "JwtKeyProvider.java", "JwtConfig.java", "NotFoundException.java", "Translations.java", "ProductionSettings.java");
    /** Llamadas cuyo texto es para el log, un fallo interno o ya viene en los dos idiomas. */
    private static final Pattern SKIPPED_CALLS = Pattern.compile("(log|logger)\\.\\w+|.*(IllegalState|IllegalArgument|XMLStream|BadJwt)Exception|(.*\\.)?pick"
            + "|(.*\\.)?(sql|append|requireNonNull)|label|DATE|TYPE|STATUS|AMOUNT|CURRENCY|ACCOUNT|CATEGORY|NOTE|TO_ACCOUNT|TO_AMOUNT|EXCHANGE_RATE"
            + "|CASH|SAVINGS|CREDIT_CARD|(.*\\.)?expenseCategoryNamed");
    private static final Pattern SPANISH = Pattern.compile("[áéíóúñ¿¡«»]|\\p{L}{2,} \\p{Ll}+");
    /** Trozos que van dentro de otro mensaje: las columnas que faltan y el nombre completo de una cuenta. */
    private static final Pattern INNER = Pattern.compile("(«(fecha|monto|cuenta)»(, )?)+|\\{} \\((Efectivo|Cuenta de ahorro|Tarjeta de crédito) \\{}\\)");
    private static final Pattern SQL = Pattern.compile("\\b(SELECT|INSERT|UPDATE|DELETE|WHERE|FROM|JOIN|ORDER BY|GROUP BY|AND|OR|VALUES|RETURNING|IS NULL|CAST|AS)\\b");

    @Test
    void todo_mensaje_del_codigo_tiene_su_traduccion() throws IOException {
        Set<String> missing = new TreeSet<>();
        for (String message : messages()) {
            String sample = message.replace("{}", "7");
            if (Translations.to(Language.ENGLISH, sample).equals(sample)) {
                missing.add(message);
            }
        }
        assertThat(missing).isEmpty();
    }

    @Test
    void la_lista_no_guarda_mensajes_que_ya_no_existen() throws IOException {
        Set<String> used = messages();
        assertThat(entries().map(entry -> entry[0]).filter(spanish -> !used.contains(spanish.replace("{t}", "{}")) && !INNER.matcher(spanish).matches())).isEmpty();
    }

    @Test
    void el_ingles_no_lleva_nada_en_espanol_y_conserva_los_datos() throws IOException {
        entries().forEach(entry -> {
            assertThat(entry[1]).doesNotContainPattern("[áéíóúñ¿¡«»]|\\b(el|la|los|las|de|del|una?|no es|para|con)\\b");
            assertThat(entry[1].split("\\{}", -1)).as(entry[0]).hasSameSizeAs(entry[0].split("\\{t?}", -1));
        });
    }

    @Test
    void los_datos_de_la_persona_no_se_tocan() {
        assertThat(Translations.to(Language.ENGLISH, "La cuenta «El usuario no existe» no existe")).isEqualTo("There’s no account named “El usuario no existe”");
        assertThat(Translations.to(Language.ENGLISH, "Algo que nadie tradujo")).isEqualTo("Algo que nadie tradujo");
        assertThat(Translations.to(Language.SPANISH, "Hay campos inválidos")).isEqualTo("Hay campos inválidos");
        assertThat(Translations.to(Language.ENGLISH, null)).isNull();
    }

    @Test
    void un_dato_puede_llevar_otro_trozo_traducible() {
        assertThat(Translations.to(Language.ENGLISH, "La cuenta «Interbank» está repetida; escribe cuál es, por ejemplo «Interbank (Cuenta de ahorro PEN)»"))
                .isEqualTo("More than one account is named “Interbank”. Enter which one, e.g., “Interbank (Savings account PEN)”");
        assertThat(Translations.to(Language.ENGLISH, "Esta copia no se puede cargar: está incompleta. Descárgala otra vez"))
                .isEqualTo("We can’t restore this backup: it’s incomplete. Download it again");
    }

    private static Stream<String[]> entries() throws IOException {
        return Files.readAllLines(CATALOG).stream().filter(line -> !line.isBlank() && !line.startsWith("#")).map(line -> line.split(" => ", 2));
    }

    /** Los mensajes, con {@code {}} donde va un dato. */
    private static Set<String> messages() throws IOException {
        Set<String> found = new TreeSet<>();
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java") && !SKIPPED_FILES.contains(f.getFileName().toString())).toList()) {
                found.addAll(new Reader(Files.readString(file)).read());
            }
        }
        Properties constraints = new Properties();
        constraints.load(new StringReader(Files.readString(Path.of("src/main/resources/ValidationMessages.properties"), StandardCharsets.UTF_8)));
        found.addAll(constraints.values().stream().map(text -> text.toString().replaceAll("\\{\\w+}", "{}")).collect(Collectors.toSet()));
        return found;
    }

    /** Recorre el código y junta cada texto con lo que se le suma: {@code "Hasta " + MAX + " filas"} es «Hasta {} filas». */
    private static final class Reader {

        private record Call(String name, StringBuilder text, boolean[] state) {
        }

        private final String code;
        private final List<String> found = new ArrayList<>();
        private final Deque<Call> calls = new ArrayDeque<>();

        Reader(String source) {
            this.code = source.replaceAll("(?s)\"\"\".*?\"\"\"", "0");
        }

        List<String> read() {
            calls.push(open(""));
            StringBuilder word = new StringBuilder();
            for (int i = 0; i < code.length(); i++) {
                char c = code.charAt(i);
                if (code.startsWith("//", i)) {
                    i = code.indexOf('\n', i);
                } else if (code.startsWith("/*", i)) {
                    i = code.indexOf("*/", i) + 1;
                } else if (c == '\'') {
                    i = code.indexOf('\'', code.charAt(i + 1) == '\\' ? i + 3 : i + 2);
                    hole();
                } else if (c == '"') {
                    int end = i + 1;
                    while (code.charAt(end) != '"') {
                        end += code.charAt(end) == '\\' ? 2 : 1;
                    }
                    calls.peek().text().append(code, i + 1, end);
                    calls.peek().state()[0] = true;
                    calls.peek().state()[1] = false;
                    i = end;
                    word.setLength(0);
                } else if (c == '(') {
                    hole();
                    calls.push(open(word.toString()));
                    word.setLength(0);
                } else if (c == ')') {
                    flush();
                    if (calls.size() > 1) {
                        calls.pop();
                    }
                    word.setLength(0);
                } else if (",;?{}=".indexOf(c) >= 0 || c == ':' || c == '>' && code.charAt(i - 1) == '-') {
                    flush();
                    word.setLength(0);
                } else if (Character.isJavaIdentifierPart(c) || c == '.') {
                    if (i > 0 && Character.isWhitespace(code.charAt(i - 1))) {
                        word.setLength(0);   // «new X», «return y»: cuenta la última palabra
                    }
                    hole();
                    word.append(c);
                } else if (c == '+') {
                    calls.peek().state()[1] = false;
                    word.setLength(0);
                } else if (!Character.isWhitespace(c)) {
                    word.setLength(0);
                }
            }
            return found;
        }

        private static Call open(String name) {
            return new Call(name, new StringBuilder(), new boolean[2]);
        }

        /** Un dato. {@code state}: si ya hay texto escrito, y si el último trozo ya es un dato. */
        private void hole() {
            Call call = calls.peek();
            if (!call.state()[1]) {
                call.text().append("{}");
                call.state()[1] = true;
            }
        }

        private void flush() {
            Call call = calls.peek();
            String text = call.text().toString();
            boolean skipped = calls.stream().anyMatch(open -> SKIPPED_CALLS.matcher(open.name()).matches());
            if (call.state()[0] && !skipped) {
                String message = call.name().equals("NotFoundException") && !text.contains(" no existe") && !text.contains(" no es ")
                        && text.matches("(El|La) .*") && !text.contains(",") ? text + " no existe" : text;
                if (!message.equals("«{}»") && SPANISH.matcher(message).find() && !SQL.matcher(message).find()) {
                    found.add(message);
                }
            }
            call.text().setLength(0);
            call.state()[0] = false;
            call.state()[1] = false;
        }
    }
}
