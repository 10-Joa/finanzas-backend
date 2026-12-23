package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.TransactionImporter;
import com.finanzas.ledger.application.port.in.ExchangeRateCommand;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ForbiddenException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ImportTransactionsServiceTest {

    private final TransactionFixture f = new TransactionFixture();
    private final LedgerScenario s = f.s;
    private final ImportTransactionsService service = new ImportTransactionsService(s.context, s.assembler, s.accounts, s.categories, s.lookup,
            s.transactions, s.tx, s.events, s.clock);

    private NewTransaction expense(LocalDate date, String amount, UUID account, UUID category, String note) {
        return new NewTransaction("EXPENSE", date, new BigDecimal(amount), account, null, null, null, category, note, null, null, null);
    }

    private NewTransaction good(String amount, String note) {
        return expense(TransactionFixture.TODAY, amount, f.cash.id(), f.food.id(), note);
    }

    @Test
    void comprueba_cada_uno_por_separado_con_las_reglas_de_siempre() {
        List<TransactionImporter.Check> checks = service.check(s.editor(), List.of(good("10", null),
                expense(TransactionFixture.TODAY.plusDays(1), "10", f.cash.id(), f.food.id(), null),
                expense(TransactionFixture.TODAY, "10", UUID.randomUUID(), f.food.id(), null),
                expense(TransactionFixture.TODAY, "10", f.cash.id(), f.salary.id(), null),
                expense(TransactionFixture.TODAY, "10", f.usd.id(), f.food.id(), null),
                expense(TransactionFixture.TODAY, "0", f.cash.id(), f.food.id(), null))).block();
        assertThat(checks).extracting(c -> c.error() == null ? "" : c.error().split(" ")[0] + " " + c.error().split(" ")[1])
                .containsExactly("", "Un movimiento", "La cuenta", "La categoría", "No hay", "El monto");
        assertThat(s.transactions.all()).isEmpty();
    }

    @Test
    void duplicado_es_la_misma_fecha_monto_y_nota() {
        service.register(s.editor(), List.of(good("10", "Taxi"), good("20", null))).block();
        List<TransactionImporter.Check> checks = service.check(s.editor(), List.of(good("10.00", " Taxi "), good("20", ""),
                good("10", "Otro"), good("11", "Taxi"), expense(TransactionFixture.TODAY.minusDays(1), "10", f.cash.id(), f.food.id(), "Taxi"))).block();
        assertThat(checks).extracting(TransactionImporter.Check::duplicate).containsExactly(true, true, false, false, false);
    }

    @Test
    void usa_el_ultimo_tipo_de_cambio_guardado() {
        s.exchangeRates.create(s.editor(), new ExchangeRateCommand("USD", "PEN", TransactionFixture.TODAY, new BigDecimal("3.75"))).block();
        service.register(s.editor(), List.of(expense(TransactionFixture.TODAY, "10", f.usd.id(), f.food.id(), null))).block();
        assertThat(s.transactions.all().getFirst().amountBase()).isEqualByComparingTo("37.50");
    }

    @Test
    void registra_en_orden_avisa_y_se_puede_borrar_junto() {
        List<UUID> ids = service.register(s.editor(), List.of(good("1", null), good("2", null))).block();
        assertThat(s.transactions.all()).extracting(Transaction::id).containsExactlyElementsOf(ids);
        assertThat(s.events.published()).hasSize(2);
        service.delete(s.editor(), ids).block();
        assertThat(ids).allMatch(s.transactions::isDeleted);
        service.delete(s.editor(), List.of()).block();
    }

    @Test
    void uno_malo_impide_registrar_el_lote_y_un_visualizador_no_puede_nada() {
        Expect.thrown(BusinessRuleException.class, () -> service.register(s.editor(), List.of(good("0", null), good("5", null))).block());
        assertThat(s.transactions.all()).isEmpty();
        Expect.thrown(ForbiddenException.class, () -> service.check(s.viewer(), List.of()).block());
        Expect.thrown(ForbiddenException.class, () -> service.delete(s.viewer(), List.of(UUID.randomUUID())).block());
    }

    @Test
    void no_acepta_cuentas_ni_categorias_archivadas() {
        f.register(f.expense("5"));
        s.manageAccounts.delete(s.editor(), f.cash.id()).block();
        assertThat(service.check(s.editor(), List.of(good("1", "a"))).block().getFirst().error()).contains("cuenta").contains("archivada");
        s.manageCategories.delete(s.editor(), f.food.id()).block();
        assertThat(service.check(s.editor(), List.of(expense(TransactionFixture.TODAY, "1", f.bank.id(), f.food.id(), null))).block()
                .getFirst().error()).contains("categoría").contains("archivada");
    }
}
