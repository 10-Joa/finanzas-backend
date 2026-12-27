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

    private record Movement(String note, BigDecimal amount, LocalDate date, UUID accountId, UUID projectId) {
    }

    private record Rule(String name, BigDecimal amount, LocalDate date, UUID accountId) {
    }

    @Test
    void al_editar_se_sabe_de_cual_se_trata() {
        UUID bank = UUID.randomUUID();
        LocalDate day = LocalDate.of(2026, 12, 7);
        Movement before = new Movement("Pan", BigDecimal.TEN, day, bank, bank);
        Map<String, Object> account = Map.of("before", bank.toString(), "after", bank.toString());
        assertThat(ChangeSet.identified(before, new Movement("Pan", BigDecimal.TWO, day, bank, bank))).isEqualTo(Map.of(
                "amount", Map.of("before", BigDecimal.TEN, "after", BigDecimal.TWO), "note", Map.of("before", "Pan", "after", "Pan"),
                "date", Map.of("before", "2026-12-07", "after", "2026-12-07"), "accountId", account));
        assertThat(ChangeSet.identified(before, new Movement(null, BigDecimal.TEN, day, bank, bank)))
                .containsEntry("note", Map.of("before", "Pan"));
        assertThat(ChangeSet.identified(before, new Movement("Pan", new BigDecimal("10.00"), day, bank, bank))).isEmpty();
        // Lo que tiene nombre se reconoce por él
        assertThat(ChangeSet.identified(new Rule("Luz", BigDecimal.ONE, day, bank), new Rule("Luz", BigDecimal.ONE, day.plusDays(1), bank)))
                .containsOnlyKeys("date", "name", "accountId");
        assertThat(ChangeSet.identified(new Rule("Luz", BigDecimal.ONE, day, null), new Rule("Agua", BigDecimal.ONE, day, null)))
                .containsOnlyKeys("name");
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
