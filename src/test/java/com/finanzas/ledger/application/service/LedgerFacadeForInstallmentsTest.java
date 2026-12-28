package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.ledger.api.AccountInfo;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.ledger.application.port.in.AccountCommand;
import com.finanzas.ledger.domain.Account;
import com.finanzas.shared.application.RequestLanguage;
import com.finanzas.shared.domain.ConflictException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

/** Lo que ledger ofrece para pagar cuotas: consultar cuentas, la categoría de intereses y deshacer un pago. */
class LedgerFacadeForInstallmentsTest {

    private final TransactionFixture f = new TransactionFixture();
    private final LedgerScenario s = f.s;

    @Test
    void informa_de_una_cuenta_del_espacio() {
        Account visa = s.createAccount(s.editor(), s.card("Visa"));
        AccountInfo info = s.facade.findAccount(s.editor(), visa.id()).block();
        assertThat(info).isEqualTo(new AccountInfo(visa.id(), visa.currency(), true, false));
        assertThat(s.facade.findAccount(s.editor(), UUID.randomUUID()).block()).isNull();
    }

    @Test
    void la_categoria_de_intereses_se_crea_una_vez_y_se_reutiliza() {
        UUID created = s.facade.expenseCategoryNamed(s.editor(), "Seguro", "Insurance").block();
        assertThat(s.facade.expenseCategoryNamed(s.editor(), "SEGURO", "INSURANCE").block()).isEqualTo(created);
        assertThat(s.facade.expenseCategoryNamed(s.editor(), "Comida", "Food").block()).isEqualTo(f.food.id());
    }

    @Test
    void la_categoria_se_crea_en_el_idioma_de_quien_paga_y_no_se_repite_en_el_otro() {
        UUID created = s.facade.expenseCategoryNamed(s.editor(), "Seguro", "Insurance").contextWrite(c -> RequestLanguage.write(c, "en")).block();
        assertThat(s.categories.findById(s.editor().workspaceId(), created).block().name()).isEqualTo("Insurance");
        assertThat(s.facade.expenseCategoryNamed(s.editor(), "Seguro", "Insurance").block()).isEqualTo(created);
    }

    @Test
    void borra_por_clave_solo_ese_movimiento() {
        NewTransaction t = new NewTransaction("EXPENSE", TransactionFixture.TODAY, BigDecimal.TEN, f.cash.id(), null, null, null,
                f.food.id(), null, null, null, null);
        RegisteredTransaction one = s.facade.registerScheduled(s.editor(), t, "interes:1").block();
        RegisteredTransaction two = s.facade.registerScheduled(s.editor(), t, "interes:2").block();
        s.facade.deleteByIdempotencyKey(s.editor(), "interes:1").block();
        s.facade.deleteByIdempotencyKey(s.editor(), "interes:1").block();   // ya borrado: no se anota otra vez
        assertThat(s.changeEvents.published()).filteredOn("action", "DELETE").singleElement().extracting("entityId").isEqualTo(one.id());
        s.facade.deleteByIdempotencyKey(s.editor(), "no existe").block();
        assertThat(s.transactions.findById(s.ws1, one.id()).block()).isNull();
        assertThat(s.transactions.findById(s.ws1, two.id()).block()).isNotNull();
    }

    @Test
    void al_borrar_un_movimiento_avisa_a_los_modulos() {
        List<UUID> notified = new ArrayList<>();
        s.deletionParticipants.add((access, id) -> Mono.fromRunnable(() -> notified.add(id)));
        UUID id = f.register(f.expense("5")).id();
        s.delete.delete(s.editor(), id).block();
        assertThat(notified).containsExactly(id);
    }

    @Test
    void no_se_cambia_la_moneda_de_una_cuenta_que_usa_otro_modulo_pero_si_su_nombre() {
        s.contributors.add((ws, id) -> Mono.just(id.equals(f.bank.id())));
        AccountCommand usd = new AccountCommand("Interbank", "SAVINGS", null, "USD", new BigDecimal("100"), null, null, null, null);
        assertThat(Expect.thrown(ConflictException.class, () -> s.manageAccounts.update(s.editor(), f.bank.id(), usd).block()).code())
                .isEqualTo("ACCOUNT_IN_USE");
        AccountCommand renamed = new AccountCommand("BCP", "SAVINGS", null, "PEN", new BigDecimal("100"), null, null, null, null);
        assertThat(s.manageAccounts.update(s.editor(), f.bank.id(), renamed).block().name()).isEqualTo("BCP");
    }
}
