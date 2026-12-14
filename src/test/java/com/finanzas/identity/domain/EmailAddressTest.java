package com.finanzas.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.ValidationException;
import org.junit.jupiter.api.Test;

class EmailAddressTest {

    @Test
    void normaliza_espacios_y_mayusculas() {
        assertThat(new EmailAddress("  Ana@Correo.COM ").value()).isEqualTo("ana@correo.com");
    }

    @Test
    void correos_que_solo_difieren_en_mayusculas_son_iguales() {
        assertThat(new EmailAddress("ANA@correo.com")).isEqualTo(new EmailAddress("ana@CORREO.com"));
    }

    @Test
    void rechaza_formatos_invalidos() {
        for (String invalid : new String[] {null, "", "   ", "sin-arroba", "a@b", "a b@c.com", "@correo.com"}) {
            ValidationException e = Expect.thrown(ValidationException.class, () -> new EmailAddress(invalid));
            assertThat(e.field()).isEqualTo("email");
        }
    }
}
