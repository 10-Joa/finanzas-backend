package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ForbiddenException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** La puerta por la que otros módulos (proyectos, ahorro, cuotas) registran dinero: mismo caso de uso, mismas reglas. */
class LedgerFacadeServiceTest {

    private final TransactionFixture f = new TransactionFixture();
    private final LedgerScenario s = f.s;

    @Test
    void registra_un_egreso_y_devuelve_el_resumen() {
        RegisteredTransaction r = s.facade.registerExpense(s.editor(), TransactionFixture.TODAY, new BigDecimal("500"), f.cash.id(), f.food.id(),
                "Pago 3 de 4", null, null, null, null).block();

        assertThat(r.type()).isEqualTo("EXPENSE");
        assertThat(r.status()).isEqualTo("POSTED");
        assertThat(r.amount()).isEqualByComparingTo("500");
        assertThat(r.currency()).isEqualTo("PEN");
        assertThat(r.amountBase()).isNull();
        assertThat(s.transactions.all()).hasSize(1);
        assertThat(s.transactions.all().get(0).note()).isEqualTo("Pago 3 de 4");
        assertThat(s.events.published()).hasSize(1);
    }

    @Test
    void registra_una_transferencia_pendiente_sin_publicar_el_evento() {
        RegisteredTransaction r = s.facade.registerTransfer(s.editor(), TransactionFixture.TODAY, new BigDecimal("300"), f.bank.id(), f.cash.id(), null,
                "Cuota 1", "PLANNED", null).block();
        assertThat(r.type()).isEqualTo("TRANSFER");
        assertThat(r.status()).isEqualTo("PLANNED");
        assertThat(s.events.published()).isEmpty();
    }

    @Test
    void aplica_las_mismas_reglas_y_la_idempotencia() {
        NewTransaction bad = new NewTransaction("EXPENSE", TransactionFixture.TODAY, BigDecimal.ZERO, f.cash.id(), null, null, null, f.food.id(), null, null, null, null);
        assertThat(Expect.thrown(BusinessRuleException.class, () -> s.facade.registerTransaction(s.editor(), bad, null).block()).code()).isEqualTo("AMOUNT_MUST_BE_POSITIVE");

        NewTransaction ok = new NewTransaction("EXPENSE", TransactionFixture.TODAY, new BigDecimal("36"), f.cash.id(), null, null, null, f.food.id(), null, null, null, null);
        RegisteredTransaction first = s.facade.registerTransaction(s.editor(), ok, "pago-proyecto-1").block();
        RegisteredTransaction retry = s.facade.registerTransaction(s.editor(), ok, "pago-proyecto-1").block();
        assertThat(retry.id()).isEqualTo(first.id());
        assertThat(s.transactions.all()).hasSize(1);
    }

    @Test
    void exige_rol_de_editor() {
        assertThat(Expect.thrown(ForbiddenException.class, () -> s.facade.registerExpense(s.viewer(), TransactionFixture.TODAY, new BigDecimal("5"), f.cash.id(),
                f.food.id(), null, null, null, null, null).block()).code()).isEqualTo("ROLE_INSUFFICIENT");
    }
}
