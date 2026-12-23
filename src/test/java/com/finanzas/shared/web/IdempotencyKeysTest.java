package com.finanzas.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.ValidationException;
import org.junit.jupiter.api.Test;

class IdempotencyKeysTest {

    @Test
    void las_claves_del_servidor_no_se_pueden_usar_desde_fuera() {
        for (String reserved : new String[] {"rule:1:2026-12", "  rule:1", "installment-payment:1", "installment-interest:1"}) {
            Expect.thrown(ValidationException.class, () -> IdempotencyKeys.fromClient(reserved));
        }
        assertThat(IdempotencyKeys.fromClient("mi-clave")).isEqualTo("mi-clave");
        assertThat(IdempotencyKeys.fromClient(null)).isNull();
    }
}
