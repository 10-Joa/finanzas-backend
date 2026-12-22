package com.finanzas.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.ValidationException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TransactionCursorTest {

    private final TransactionCursor cursor = new TransactionCursor(LocalDate.of(2026, 12, 9),
            Instant.parse("2026-12-09T15:30:00.123456Z"), UUID.fromString("11111111-1111-4111-8111-111111111111"));

    @Test
    void se_codifica_y_se_decodifica_sin_perder_nada() {
        assertThat(TransactionCursor.decode(cursor.encode())).isEqualTo(cursor);
    }

    @Test
    void el_texto_es_opaco_y_seguro_para_una_url() {
        String text = cursor.encode();
        assertThat(text).matches("[A-Za-z0-9_-]+");
        assertThat(text).doesNotContain("2026");
    }

    @Test
    void un_cursor_ilegible_o_manipulado_es_un_error_de_validacion_del_parametro_cursor() {
        String wrongVersion = Base64.getUrlEncoder().withoutPadding().encodeToString("v9|2026-12-09|2026-12-09T15:30:00Z|11111111-1111-4111-8111-111111111111".getBytes(StandardCharsets.UTF_8));
        String badDate = Base64.getUrlEncoder().withoutPadding().encodeToString("v1|ayer|2026-12-09T15:30:00Z|11111111-1111-4111-8111-111111111111".getBytes(StandardCharsets.UTF_8));
        String badId = Base64.getUrlEncoder().withoutPadding().encodeToString("v1|2026-12-09|2026-12-09T15:30:00Z|no-es-uuid".getBytes(StandardCharsets.UTF_8));
        String missingPart = Base64.getUrlEncoder().withoutPadding().encodeToString("v1|2026-12-09".getBytes(StandardCharsets.UTF_8));
        for (String bad : new String[] {"", "###", "abc", wrongVersion, badDate, badId, missingPart}) {
            assertThat(Expect.thrown(ValidationException.class, () -> TransactionCursor.decode(bad)).field()).as(bad).isEqualTo("cursor");
        }
    }
}
