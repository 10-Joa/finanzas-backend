package com.finanzas.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.ValidationException;
import java.time.ZoneId;
import java.util.Currency;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;

class WorkspaceTest {

    private static final Currency PEN = Currency.getInstance("PEN");
    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    @Test
    void crear_sin_opcionales_usa_los_valores_por_defecto() {
        Workspace ws = Workspace.create("  Hogar  ", PEN, LIMA, null, null, null);
        assertThat(ws.name()).isEqualTo("Hogar");
        assertThat(ws.weekStartsOn()).isEqualTo(WeekStart.MONDAY);
        assertThat(ws.cardAccountingMode()).isEqualTo(CardAccountingMode.ON_PAYMENT);
        assertThat(ws.enabledModules()).containsExactlyInAnyOrder(ModuleName.values());
    }

    @Test
    void el_nombre_es_obligatorio_y_admite_hasta_120_caracteres() {
        assertThat(Expect.thrown(ValidationException.class, () -> Workspace.create(" ", PEN, LIMA, null, null, null)).field())
                .isEqualTo("name");
        assertThat(Expect.thrown(ValidationException.class, () -> Workspace.create(null, PEN, LIMA, null, null, null)).field())
                .isEqualTo("name");
        Expect.thrown(ValidationException.class, () -> Workspace.create("x".repeat(121), PEN, LIMA, null, null, null));
        assertThat(Workspace.create("x".repeat(120), PEN, LIMA, null, null, null).name()).hasSize(120);
    }

    @Test
    void cambiar_ajustes_solo_toca_lo_enviado_y_no_modifica_el_original() {
        Workspace original = Workspace.create("Hogar", PEN, LIMA, null, null, null);
        Workspace changed = original.withSettings("Casa", null, null, WeekStart.SUNDAY, null, EnumSet.of(ModuleName.SAVINGS));

        assertThat(changed.id()).isEqualTo(original.id());
        assertThat(changed.name()).isEqualTo("Casa");
        assertThat(changed.baseCurrency()).isEqualTo(PEN);
        assertThat(changed.timezone()).isEqualTo(LIMA);
        assertThat(changed.weekStartsOn()).isEqualTo(WeekStart.SUNDAY);
        assertThat(changed.cardAccountingMode()).isEqualTo(CardAccountingMode.ON_PAYMENT);
        assertThat(changed.enabledModules()).containsExactly(ModuleName.SAVINGS);
        assertThat(original.name()).isEqualTo("Hogar");
        assertThat(original.enabledModules()).hasSize(ModuleName.values().length);
    }

    @Test
    void un_nombre_en_blanco_al_cambiar_ajustes_es_invalido() {
        Workspace original = Workspace.create("Hogar", PEN, LIMA, null, null, null);
        Expect.thrown(ValidationException.class, () -> original.withSettings(" ", null, null, null, null, null));
    }

    @Test
    void se_pueden_desactivar_todos_los_modulos_opcionales() {
        Workspace ws = Workspace.create("Hogar", PEN, LIMA, null, null, null).withSettings(null, null, null, null, null, EnumSet.noneOf(ModuleName.class));
        assertThat(ws.enabledModules()).isEmpty();
    }
}
