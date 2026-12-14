package com.finanzas.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.ValidationException;
import org.junit.jupiter.api.Test;

class PasswordPolicyTest {

    @Test
    void acepta_de_8_caracteres_a_72_bytes() {
        PasswordPolicy.validate("12345678", "password");
        PasswordPolicy.validate("a".repeat(72), "password");
    }

    @Test
    void rechaza_menos_de_8_caracteres() {
        ValidationException e = Expect.thrown(ValidationException.class, () -> PasswordPolicy.validate("1234567", "password"));
        assertThat(e.field()).isEqualTo("password");
    }

    @Test
    void rechaza_mas_de_72_bytes_aunque_tenga_menos_caracteres() {
        // 40 letras "ñ" = 40 caracteres pero 80 bytes en UTF-8
        Expect.thrown(ValidationException.class, () -> PasswordPolicy.validate("ñ".repeat(40), "newPassword"));
        Expect.thrown(ValidationException.class, () -> PasswordPolicy.validate("a".repeat(73), "newPassword"));
    }

    @Test
    void rechaza_nulo() {
        Expect.thrown(ValidationException.class, () -> PasswordPolicy.validate(null, "password"));
    }
}
