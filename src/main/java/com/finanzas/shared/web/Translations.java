package com.finanzas.shared.web;

import com.finanzas.shared.application.RequestLanguage;
import com.finanzas.shared.domain.Language;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.web.server.ServerWebExchange;

/**
 * Traduce al salir los mensajes que el servidor escribe en español. Las frases están en {@code i18n/en.txt}: {@code {}} es un dato
 * y {@code {t}}, otro trozo que también se traduce. Lo que no esté en la lista sale en español; {@code TranslationsTest} avisa.
 */
public final class Translations {

    private static final String SEPARATOR = " => ";
    private static final Map<String, String> EXACT = new HashMap<>();
    private static final List<Phrase> WITH_VALUES = new ArrayList<>();

    static {
        for (String line : read()) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] pair = line.split(SEPARATOR, 2);
            if (pair[0].contains("{")) {
                WITH_VALUES.add(Phrase.of(pair[0], pair[1]));
            } else {
                EXACT.put(pair[0], pair[1]);
            }
        }
        // La más concreta primero: «{} no existe» también encajaría con otras
        WITH_VALUES.sort(Comparator.comparingInt(Phrase::fixedLength).reversed());
    }

    private Translations() {
    }

    public static String to(Language language, String spanish) {
        if (language == Language.SPANISH || spanish == null) {
            return spanish;
        }
        String exact = EXACT.get(spanish);
        if (exact != null) {
            return exact;
        }
        for (Phrase phrase : WITH_VALUES) {
            List<String> values = phrase.valuesIn(spanish);
            if (values != null) {
                return phrase.write(values, value -> to(language, value));
            }
        }
        return spanish;
    }

    /** En el idioma de esa petición. */
    static String to(ServerWebExchange exchange, String spanish) {
        return to(RequestLanguage.parse(exchange.getRequest().getHeaders().getFirst(HttpHeaders.ACCEPT_LANGUAGE)), spanish);
    }

    private static List<String> read() {
        try (InputStream file = Translations.class.getResourceAsStream("/i18n/en.txt")) {
            return new String(file.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** {@code fixed}: lo que va alrededor de los huecos. Se busca sin expresiones regulares: el dato puede ser un texto largo. */
    private record Phrase(List<String> fixed, List<Boolean> translated, String english) {

        private static final String HOLE = "\\{t?}";

        static Phrase of(String spanish, String english) {
            List<Boolean> translated = new ArrayList<>();
            var holes = Pattern.compile(HOLE).matcher(spanish);
            while (holes.find()) {
                translated.add(holes.group().equals("{t}"));
            }
            return new Phrase(List.of(spanish.split(HOLE, -1)), translated, english);
        }

        int fixedLength() {
            return fixed.stream().mapToInt(String::length).sum();
        }

        /** Los datos, o null si no es esta frase. */
        List<String> valuesIn(String text) {
            String end = fixed.getLast();
            if (!text.startsWith(fixed.getFirst()) || !text.endsWith(end)) {
                return null;
            }
            int limit = text.length() - end.length();
            int from = fixed.getFirst().length();
            List<String> values = new ArrayList<>();
            for (String next : fixed.subList(1, fixed.size() - 1)) {
                int at = text.indexOf(next, from);
                if (at < 0) {
                    return null;
                }
                values.add(text.substring(from, at));
                from = at + next.length();
            }
            if (from > limit) {
                return null;
            }
            values.add(text.substring(from, limit));
            return values;
        }

        String write(List<String> values, UnaryOperator<String> translate) {
            String[] around = english.split("\\{}", -1);
            StringBuilder result = new StringBuilder(around[0]);
            for (int i = 0; i < values.size(); i++) {
                result.append(translated.get(i) ? translate.apply(values.get(i)) : values.get(i)).append(around[i + 1]);
            }
            return result.toString();
        }
    }
}
