package com.finanzas.shared.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.shared.domain.Language;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RequestLanguageTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "en|ENGLISH", "en-US,en;q=0.9|ENGLISH", "EN-gb|ENGLISH", "fr-FR,en;q=0.8,es;q=0.5|ENGLISH", "es;q=0.2,en;q=0.9|ENGLISH",
        "es-PE,es;q=0.9,en;q=0.8|SPANISH", "en;q=0,es|SPANISH", "en;q=0|SPANISH", "fr|SPANISH", "enm|SPANISH", "*|SPANISH", "''|SPANISH", "|SPANISH", "en;q=abc|SPANISH", "%%%|SPANISH"})
    void elige_el_preferido_de_los_dos_que_hay(String header, Language language) {
        assertThat(RequestLanguage.parse(header)).isEqualTo(language);
    }

    @Test
    void sin_peticion_en_curso_es_espanol() {
        assertThat(RequestLanguage.current().block()).isEqualTo(Language.SPANISH);
        assertThat(RequestLanguage.current().contextWrite(context -> RequestLanguage.write(context, "en")).block()).isEqualTo(Language.ENGLISH);
    }
}
