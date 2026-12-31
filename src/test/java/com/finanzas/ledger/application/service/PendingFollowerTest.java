package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.ScheduledData;
import com.finanzas.ledger.application.port.in.CategoryCommand;
import com.finanzas.ledger.application.port.in.ExchangeRateCommand;
import com.finanzas.ledger.application.port.in.TransactionCommand;
import com.finanzas.ledger.domain.Category;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.domain.ForbiddenException;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Al editar un fijo, lo que aún está por confirmar cambia con él. */
class PendingFollowerTest {

    private static final String RULE = "rule:1:";

    private final TransactionFixture f = new TransactionFixture();
    private final LedgerScenario s = f.s;
    private final Category home = s.manageCategories.create(s.editor(), new CategoryCommand("Casa", "EXPENSE", null)).block();
    private final ScheduledData before = data("EXPENSE", "50", f.cash.id(), f.food.id(), "Luz");

    private static ScheduledData data(String type, String amount, UUID account, UUID category, String name) {
        return new ScheduledData(type, new BigDecimal(amount), account, category, name);
    }

    private UUID generated(String key, String status) {
        return s.facade.registerScheduled(s.editor(), new NewTransaction(before.type(), TransactionFixture.TODAY, before.amount(),
                before.accountId(), null, null, null, before.categoryId(), before.note(), null, null, status), key).block().id();
    }

    private void byHand(UUID id, String type, String amount, UUID account, UUID toAccount, UUID category, String note) {
        s.update.update(s.editor(), id, new TransactionCommand(type, TransactionFixture.TODAY, new BigDecimal(amount), account, "PLANNED",
                toAccount, null, null, category, note, null, null), null).block();
    }

    private void change(ScheduledData from, ScheduledData to) {
        s.facade.updateScheduled(s.editor(), RULE, from, to).block();
    }

    private Transaction get(UUID id) {
        return s.transactions.findById(s.ws1, id).block();
    }

    private static void assertIs(Transaction t, ScheduledData expected) {
        assertThat(new ScheduledData(t.type().name(), t.amount().amount().stripTrailingZeros(), t.accountId(), t.categoryId(), t.note()))
                .isEqualTo(new ScheduledData(expected.type(), expected.amount().stripTrailingZeros(), expected.accountId(),
                        expected.categoryId(), expected.note()));
    }

    @Test
    void lo_que_esta_por_confirmar_toma_todo_lo_nuevo_y_conserva_su_fecha() {
        UUID id = generated(RULE + "2026-12", "PLANNED");
        ScheduledData after = data("INCOME", "80", f.bank.id(), f.salary.id(), "Sueldo");

        change(before, after);

        assertIs(get(id), after);
        assertThat(get(id).date()).isEqualTo(TransactionFixture.TODAY);
        assertThat(get(id).isPosted()).isFalse();
        // Otra vez, ya modificado por la primera
        ScheduledData again = data("EXPENSE", "90", f.cash.id(), home.id(), "Agua");
        change(after, again);
        assertIs(get(id), again);
    }

    @Test
    void no_toca_lo_confirmado_lo_borrado_ni_lo_de_otra_regla() {
        UUID posted = generated(RULE + "2026-10", "POSTED");
        UUID confirmed = generated(RULE + "2026-11", "PLANNED");
        s.confirm.confirm(s.editor(), confirmed).block();
        UUID another = generated("rule:12:2026-12", "PLANNED");
        UUID deleted = generated(RULE + "2026-09", "PLANNED");
        s.delete.delete(s.editor(), deleted).block();

        change(before, data("INCOME", "80", f.bank.id(), f.salary.id(), "Sueldo"));

        assertIs(get(posted), before);
        assertIs(get(confirmed), before);
        assertIs(get(another), before);
        assertThat(s.transactions.isDeleted(deleted)).isTrue();
    }

    @Test
    void uno_que_quedo_atras_y_nadie_toco_se_pone_al_dia() {
        UUID id = generated(RULE + "2026-12", "PLANNED");
        ScheduledData current = data("INCOME", "50", f.cash.id(), f.salary.id(), "Luz");

        change(current, current);

        assertIs(get(id), current);
    }

    @Test
    void lo_corregido_a_mano_se_respeta_y_lo_demas_sigue_a_la_regla() {
        UUID id = generated(RULE + "2026-12", "PLANNED");
        byHand(id, "EXPENSE", "63.40", f.cash.id(), null, home.id(), "Luz");

        change(before, data("EXPENSE", "80", f.bank.id(), f.food.id(), "Luz del sur"));

        assertIs(get(id), data("EXPENSE", "63.40", f.bank.id(), home.id(), "Luz del sur"));
    }

    @Test
    void la_cuenta_la_nota_y_el_tipo_corregidos_a_mano_tambien() {
        UUID id = generated(RULE + "2026-12", "PLANNED");
        byHand(id, "INCOME", "50", f.bank.id(), null, f.salary.id(), "Devolución");

        change(before, data("EXPENSE", "80", f.cash.id(), home.id(), "Luz del sur"));

        assertIs(get(id), data("INCOME", "80", f.bank.id(), f.salary.id(), "Devolución"));
    }

    @Test
    void si_la_regla_cambia_de_tipo_la_categoria_corregida_ya_no_sirve() {
        UUID id = generated(RULE + "2026-12", "PLANNED");
        byHand(id, "EXPENSE", "50", f.cash.id(), null, home.id(), "Luz");

        change(before, data("INCOME", "50", f.cash.id(), f.salary.id(), "Luz"));

        assertIs(get(id), data("INCOME", "50", f.cash.id(), f.salary.id(), "Luz"));
    }

    @Test
    void uno_convertido_en_transferencia_ya_no_sigue_a_la_regla() {
        UUID id = generated(RULE + "2026-12", "PLANNED");
        byHand(id, "TRANSFER", "50", f.cash.id(), f.bank.id(), null, "Luz");
        Transaction transfer = get(id);

        change(before, data("INCOME", "80", f.cash.id(), f.salary.id(), "Sueldo"));

        assertThat(get(id)).isEqualTo(transfer);
    }

    @Test
    void sin_cambios_no_se_guarda_nada() {
        UUID id = generated(RULE + "2026-12", "PLANNED");
        int events = s.changeEvents.published().size();
        change(before, before);
        assertThat(get(id).version()).isZero();
        assertThat(s.changeEvents.published()).hasSize(events);
    }

    @Test
    void al_pasar_a_otra_moneda_toma_el_monto_nuevo_y_su_tipo_de_cambio() {
        UUID id = generated(RULE + "2026-12", "PLANNED");
        byHand(id, "EXPENSE", "63.40", f.cash.id(), null, f.food.id(), "Luz");
        ScheduledData dollars = data("EXPENSE", "20", f.usd.id(), f.food.id(), "Luz");

        change(before, dollars);
        assertIs(get(id), data("EXPENSE", "63.40", f.cash.id(), f.food.id(), "Luz"));   // sin tipo de cambio no puede pasar

        s.exchangeRates.create(s.editor(), new ExchangeRateCommand("USD", "PEN",
                TransactionFixture.TODAY, new BigDecimal("3.75"))).block();
        change(before, dollars);
        assertIs(get(id), dollars);
        assertThat(get(id).amountBase()).isEqualByComparingTo("75");
    }

    @Test
    void el_monto_de_la_regla_no_va_a_una_cuenta_de_otra_moneda_elegida_a_mano() {
        UUID id = generated(RULE + "2026-12", "PLANNED");
        s.update.update(s.editor(), id, new TransactionCommand("EXPENSE", TransactionFixture.TODAY, new BigDecimal("50"), f.usd.id(), "PLANNED",
                null, null, new BigDecimal("3.75"), f.food.id(), "Luz", null, null), null).block();

        change(before, data("EXPENSE", "80", f.cash.id(), f.food.id(), "Agua"));

        assertIs(get(id), data("EXPENSE", "50", f.usd.id(), f.food.id(), "Agua"));
        assertThat(get(id).exchangeRate()).isEqualByComparingTo("3.75");
    }

    @Test
    void exige_editor() {
        Expect.thrown(ForbiddenException.class, () -> s.facade.updateScheduled(s.viewer(), RULE, before, before).block());
    }
}
