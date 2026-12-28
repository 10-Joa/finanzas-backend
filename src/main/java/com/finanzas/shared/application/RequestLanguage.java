package com.finanzas.shared.application;

import com.finanzas.shared.domain.Language;
import java.util.List;
import java.util.Locale;
import reactor.core.publisher.Mono;
import reactor.util.context.Context;

/** El idioma de la petición en curso ({@code Accept-Language}). Lo deja {@code RequestIdFilter}. Un job no tiene: español. */
public final class RequestLanguage {

    private RequestLanguage() {
    }

    public static Context write(Context context, String header) {
        return context.put(RequestLanguage.class, parse(header));
    }

    public static Mono<Language> current() {
        return Mono.deferContextual(context -> Mono.just(context.getOrDefault(RequestLanguage.class, Language.SPANISH)));
    }

    /** El que se prefiera de los dos que hay. Sin cabecera, o si no se entiende, español. */
    public static Language parse(String header) {
        if (header == null || header.isBlank()) {
            return Language.SPANISH;
        }
        List<Locale.LanguageRange> wanted;
        try {
            wanted = Locale.LanguageRange.parse(header);
        } catch (IllegalArgumentException e) {
            return Language.SPANISH;
        }
        return wanted.stream().filter(range -> range.getWeight() > 0).map(Locale.LanguageRange::getRange)
                .filter(range -> range.matches("(es|en)(-.*)?")).findFirst().map(Language::of).orElse(Language.SPANISH);
    }
}
