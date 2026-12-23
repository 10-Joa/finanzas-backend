package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ValidationException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

/** Al corregir un movimiento se avisa a los módulos, y una transferencia a la moneda base ya dice su tipo de cambio. */
class TransactionCorrectionsTest {

    private final TransactionFixture f = new TransactionFixture();
    private final LedgerScenario s = f.s;

    @Test
    void al_editar_avisa_con_el_movimiento_ya_corregido() {
        List<RegisteredTransaction> seen = new ArrayList<>();
        s.updateParticipants.add((access, movement) -> Mono.fromRunnable(() -> seen.add(movement)));
        Transaction t = f.register(f.transfer("100", f.cash.id(), f.bank.id(), null));
        s.update.update(s.editor(), t.id(), f.transfer("80", f.cash.id(), f.bank.id(), null)).block();
        assertThat(seen).hasSize(1);
        assertThat(seen.get(0).id()).isEqualTo(t.id());
        assertThat(seen.get(0).amount()).isEqualByComparingTo("80");
        assertThat(seen.get(0).toAccountId()).isEqualTo(f.bank.id());
    }

    @Test
    void un_modulo_puede_rechazar_la_edicion() {
        s.updateParticipants.add((access, movement) -> Mono.error(new ValidationException("type", "no")));
        Transaction t = f.register(f.expense("5"));
        Expect.thrown(ValidationException.class, () -> s.update.update(s.editor(), t.id(), f.expense("6")).block());
    }

    @Test
    void el_tipo_de_cambio_sale_de_lo_que_entra_si_no_hay_otro() {
        Transaction t = f.register(f.transfer("100", f.usd.id(), f.bank.id(), "375"));
        assertThat(t.exchangeRate()).isEqualByComparingTo("3.75");
        assertThat(t.amountBase()).isEqualByComparingTo("375");
        assertThat(Expect.thrown(BusinessRuleException.class, () -> f.register(f.expense(TransactionFixture.TODAY, "5", f.usd.id()))).code())
                .isEqualTo("EXCHANGE_RATE_REQUIRED");
    }
}
