package com.finanzas.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.ValidationException;
import org.junit.jupiter.api.Test;

class IdempotencyTest {

    @Test
    void la_cabecera_vacia_es_sin_clave_y_se_limpian_los_espacios() {
        assertThat(Idempotency.cleanKey(null)).isNull();
        assertThat(Idempotency.cleanKey("   ")).isNull();
        assertThat(Idempotency.cleanKey("  abc-123 ")).isEqualTo("abc-123");
    }

    @Test
    void admite_hasta_100_caracteres() {
        assertThat(Idempotency.cleanKey("k".repeat(100))).hasSize(100);
        assertThat(Expect.thrown(ValidationException.class, () -> Idempotency.cleanKey("k".repeat(101))).field()).isEqualTo("Idempotency-Key");
    }

    @Test
    void reconoce_el_mismo_cuerpo_por_su_huella() {
        Idempotency a = new Idempotency("k", "hash-1");
        assertThat(a.sameRequest(new Idempotency("k", "hash-1"))).isTrue();
        assertThat(a.sameRequest(new Idempotency("k", "hash-2"))).isFalse();
        assertThat(a.sameRequest(null)).isFalse();
    }
}
