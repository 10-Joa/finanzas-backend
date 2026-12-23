package com.finanzas.shared.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ChangeSetTest {

    private enum Color {
        RED
    }

    private record Sample(UUID id, String name, BigDecimal amount, Money price, Color color, LocalDate date, UserId owner,
                          List<Color> colors, List<Sample> nested, String passwordHash, String resetToken, int version) {
    }

    private static Sample sample(String name, String amount) {
        return new Sample(UUID.randomUUID(), name, new BigDecimal(amount), Money.of("5", "PEN"), Color.RED, LocalDate.of(2026, 12, 7),
                UserId.of("11111111-1111-4111-8111-111111111111"), List.of(Color.RED), List.of(), "h", "t", 3);
    }

    @Test
    void al_editar_solo_salen_los_campos_que_cambian() {
        assertThat(ChangeSet.between(sample("Caja", "10"), sample("Mi efectivo", "10.00")))
                .isEqualTo(Map.of("name", Map.of("before", "Caja", "after", "Mi efectivo")));
    }

    @Test
    void al_crear_solo_hay_despues_y_al_borrar_solo_antes() {
        Map<String, Object> created = ChangeSet.between(null, sample("Caja", "10"));
        assertThat(created).containsEntry("name", Map.of("after", "Caja")).containsEntry("price", Map.of("after", new BigDecimal("5.00")))
                .containsEntry("color", Map.of("after", "RED")).containsEntry("date", Map.of("after", "2026-12-07"))
                .containsEntry("owner", Map.of("after", "11111111-1111-4111-8111-111111111111"))
                .containsEntry("colors", Map.of("after", List.of("RED")));
        assertThat(ChangeSet.between(sample("Caja", "10"), null)).containsEntry("name", Map.of("before", "Caja"));
    }

    @Test
    void nunca_salen_secretos_ni_campos_tecnicos_ni_listas_de_objetos() {
        Sample withNested = new Sample(UUID.randomUUID(), "x", null, null, null, null, null, null, List.of(sample("y", "1")), "h", "t", 1);
        assertThat(ChangeSet.between(null, withNested)).containsOnlyKeys("name");
    }

    @Test
    void vaciar_un_campo_deja_solo_el_valor_anterior() {
        assertThat(ChangeSet.between(sample("Caja", "10"), sample(null, "10"))).isEqualTo(Map.of("name", Map.of("before", "Caja")));
    }
}
