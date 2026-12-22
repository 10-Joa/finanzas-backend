package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.ledger.application.port.in.TransactionCommand;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RequestFingerprintTest {

    private static final UUID ACCOUNT = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID CATEGORY = UUID.fromString("22222222-2222-4222-8222-222222222222");

    private static TransactionCommand command(String type, String amount, String status, String note) {
        return new TransactionCommand(type, LocalDate.of(2026, 12, 7), new BigDecimal(amount), ACCOUNT, status, null, null, null, CATEGORY, note, null, null);
    }

    @Test
    void el_mismo_cuerpo_da_la_misma_huella_aunque_cambie_el_formato() {
        String base = RequestFingerprint.of(command("EXPENSE", "36", null, "Pack"));
        assertThat(RequestFingerprint.of(command("expense", "36.00", "POSTED", "  Pack "))).isEqualTo(base);
        assertThat(RequestFingerprint.of(command("EXPENSE", "3.6E+1", " posted ", "Pack"))).isEqualTo(base);
        assertThat(base).hasSize(64).matches("[0-9a-f]+");
    }

    @Test
    void cualquier_cambio_de_significado_cambia_la_huella() {
        String base = RequestFingerprint.of(command("EXPENSE", "36", null, "Pack"));
        assertThat(RequestFingerprint.of(command("EXPENSE", "37", null, "Pack"))).isNotEqualTo(base);
        assertThat(RequestFingerprint.of(command("INCOME", "36", null, "Pack"))).isNotEqualTo(base);
        assertThat(RequestFingerprint.of(command("EXPENSE", "36", "PLANNED", "Pack"))).isNotEqualTo(base);
        assertThat(RequestFingerprint.of(command("EXPENSE", "36", null, "Otro"))).isNotEqualTo(base);
        TransactionCommand otherAccount = new TransactionCommand("EXPENSE", LocalDate.of(2026, 12, 7), new BigDecimal("36"), UUID.randomUUID(), null, null, null, null, CATEGORY, "Pack", null, null);
        assertThat(RequestFingerprint.of(otherAccount)).isNotEqualTo(base);
    }

    @Test
    void los_campos_vacios_no_se_confunden_entre_si() {
        TransactionCommand withNote = new TransactionCommand("EXPENSE", LocalDate.of(2026, 12, 7), BigDecimal.ONE, ACCOUNT, null, null, null, null, null, "x", null, null);
        TransactionCommand withProject = new TransactionCommand("EXPENSE", LocalDate.of(2026, 12, 7), BigDecimal.ONE, ACCOUNT, null, null, null, null, null, null, CATEGORY, null);
        assertThat(RequestFingerprint.of(withNote)).isNotEqualTo(RequestFingerprint.of(withProject));
    }
}
