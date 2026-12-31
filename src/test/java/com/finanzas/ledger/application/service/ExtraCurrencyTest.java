package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.ledger.application.port.in.AccountCommand;
import com.finanzas.ledger.application.port.in.CardPayment;
import com.finanzas.ledger.application.port.in.CardPaymentCommand;
import com.finanzas.ledger.application.port.in.StatementCommand;
import com.finanzas.ledger.application.port.in.TransactionCommand;
import com.finanzas.ledger.application.port.in.TransactionQuery;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.domain.CardStatement;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

/** Una tarjeta con deuda en dos monedas. «Hoy» es 2026-12-07 y la tarjeta corta los 20: el último corte es el 2026-11-20. */
class ExtraCurrencyTest {

    private final TransactionFixture f = new TransactionFixture();
    private final LedgerScenario s = f.s;
    private final Account card = s.createAccount(s.editor(), s.card("Visa"));

    private Account enable(String currency, String opening) {
        return s.extraCurrency.enable(s.editor(), card.id(), currency, opening == null ? null : new BigDecimal(opening)).block();
    }

    private Account now(Account account) {
        return s.accounts.findById(s.ws1, account.id()).block();
    }

    private String invalid(Expect.Action action) {
        return Expect.thrown(ValidationException.class, action).getMessage();
    }

    private AccountCommand as(String name, String type, String currency) {
        return new AccountCommand(name, type, null, currency, BigDecimal.ZERO, null, null, null, null);
    }

    private CardPaymentCommand payment(UUID from, String amount, String extra, String cost, String interest) {
        return new CardPaymentCommand(from, TransactionFixture.TODAY, new BigDecimal(amount), extra == null ? null : new BigDecimal(extra),
                cost == null ? null : new BigDecimal(cost), interest == null ? null : new BigDecimal(interest),
                interest == null ? null : f.food.id(), "Intereses", "Pago");
    }

    private List<Transaction> movements() {
        return s.transactionQuery.list(s.viewer(), new TransactionQuery(null, null, card.id(), null, null, null, null, null, null)).block().items();
    }

    @Test
    void crea_otra_cuenta_unida_a_la_tarjeta_y_repetirlo_no_crea_dos() {
        Account extra = enable("USD", "-25");

        assertThat(extra.mainCardId()).isEqualTo(card.id());
        assertThat(extra.name()).isEqualTo("Visa");
        assertThat(extra.openingBalance()).isEqualTo(Money.of("-25", "USD"));
        assertThat(extra.closingDay()).isNull();
        assertThat(enable("USD", null)).isEqualTo(extra);
        assertThat(enable("USD", "-30").openingBalance()).isEqualTo(Money.of("-30", "USD"));
        assertThat(s.accounts.findAll(s.ws1, true).filter(a -> "Visa".equals(a.name())).count().block()).isEqualTo(2);
    }

    @Test
    void rechaza_la_misma_moneda_una_tercera_y_lo_que_no_es_una_tarjeta() {
        invalid(() -> enable("PEN", null));
        Account extra = enable("USD", null);
        invalid(() -> enable("EUR", null));
        for (UUID other : List.of(f.cash.id(), extra.id())) {
            assertThat(Expect.thrown(BusinessRuleException.class, () -> s.extraCurrency.enable(s.editor(), other, "EUR", null).block()).code())
                    .isEqualTo("NOT_A_CREDIT_CARD");
        }
        Expect.thrown(ForbiddenException.class, () -> s.extraCurrency.enable(s.viewer(), card.id(), "USD", null).block());
    }

    @Test
    void la_segunda_moneda_sigue_el_nombre_de_la_tarjeta_y_no_se_edita_sola() {
        Account extra = enable("USD", null);

        s.manageAccounts.update(s.editor(), card.id(), s.card("Visa Oro")).block();

        assertThat(now(extra).name()).isEqualTo("Visa Oro");
        invalid(() -> s.manageAccounts.update(s.editor(), extra.id(), as("Otra", "CREDIT_CARD", "USD")).block());
        invalid(() -> s.manageAccounts.update(s.editor(), card.id(), as("Visa Oro", "CREDIT_CARD", "EUR")).block());
        invalid(() -> s.manageAccounts.update(s.editor(), card.id(), as("Visa Oro", "SAVINGS", "PEN")).block());
        assertThat(now(card).currency().getCurrencyCode()).isEqualTo("PEN");
    }

    @Test
    void se_archivan_y_vuelven_juntas() {
        Account extra = enable("USD", null);
        s.usage.accountHasTransactions(extra.id());

        s.manageAccounts.delete(s.owner(), card.id()).block();
        assertThat(List.of(now(card), now(extra))).allMatch(Account::archived);
        invalid(() -> s.manageAccounts.restore(s.editor(), extra.id()).block());

        assertThat(s.manageAccounts.restore(s.editor(), card.id()).block().id()).isEqualTo(card.id());
        assertThat(List.of(now(card), now(extra))).noneMatch(Account::archived);
    }

    @Test
    void sin_movimientos_se_borran_las_dos_y_si_una_se_usa_ninguna() {
        Account extra = enable("USD", null);
        s.contributors.add((ws, id) -> Mono.just(id.equals(extra.id()) && !s.accounts.isDeleted(f.usd.id())));

        assertThat(Expect.thrown(ConflictException.class, () -> s.manageAccounts.delete(s.owner(), card.id()).block()).code()).isEqualTo("ACCOUNT_IN_USE");
        assertThat(Expect.thrown(ConflictException.class, () -> s.purge.purge(s.owner(), card.id()).block()).code()).isEqualTo("ACCOUNT_IN_USE");
        assertThat(s.accounts.isDeleted(card.id())).isFalse();

        s.manageAccounts.delete(s.owner(), f.usd.id()).block();
        s.manageAccounts.delete(s.owner(), card.id()).block();
        assertThat(s.accounts.isDeleted(card.id())).isTrue();
        assertThat(s.accounts.isDeleted(extra.id())).isTrue();
    }

    @Test
    void borrar_con_movimientos_se_lleva_los_de_las_dos_monedas() {
        Account extra = enable("USD", null);
        f.register(f.transfer("37", f.bank.id(), extra.id(), "10"));
        f.register(f.transfer("50", f.bank.id(), card.id(), null));

        var preview = s.purge.preview(s.editor(), card.id()).block();
        assertThat(preview.transactions()).isEqualTo(2);
        assertThat(preview.affectedAccounts()).hasSize(1).allMatch(a -> a.change().equals(Money.of("87", "PEN")));

        s.purge.purge(s.owner(), card.id()).block();
        assertThat(movements()).isEmpty();
        assertThat(s.accounts.isDeleted(extra.id())).isTrue();
    }

    @Test
    void el_estado_de_cuenta_guarda_las_dos_partes_y_el_total() {
        StatementCommand real = new StatementCommand(LocalDate.of(2026, 12, 20), LocalDate.of(2027, 1, 15), new BigDecimal("850"), null,
                new BigDecimal("40"), new BigDecimal("1010"));
        invalid(() -> s.manageStatements.upsert(s.editor(), card.id(), "2026-12", real).block());
        Account extra = enable("USD", null);

        CardStatement saved = s.manageStatements.upsert(s.editor(), card.id(), "2026-12", real).block();

        assertThat(saved.extraAmount()).isEqualByComparingTo("40");
        assertThat(saved.totalAmount()).isEqualTo(Money.of("1010", "PEN"));
        assertThat(Expect.thrown(BusinessRuleException.class, () -> s.manageStatements.upsert(s.editor(), extra.id(), "2026-12", real).block()).code())
                .isEqualTo("NOT_A_CREDIT_CARD");
    }

    @Test
    void un_pago_baja_las_dos_deudas_y_anota_los_intereses_en_el_ultimo_corte() {
        Account extra = enable("USD", null);

        CardPayment both = s.payCard.pay(s.editor(), card.id(), payment(f.bank.id(), "870", "40", "140", "20"), "clave").block();
        CardPayment again = s.payCard.pay(s.editor(), card.id(), payment(f.bank.id(), "870", "40", "140", "20"), "clave").block();

        Transaction paid = both.payment();
        assertThat(again.payment().id()).isEqualTo(paid.id());
        assertThat(both.extraPayment().toAccountId()).isEqualTo(extra.id());
        assertThat(paid.toAccountId()).isEqualTo(card.id());
        assertThat(paid.amount()).isEqualTo(Money.of("870", "PEN"));
        List<Transaction> all = movements();
        assertThat(all).hasSize(3);
        assertThat(all).filteredOn(t -> extra.id().equals(t.toAccountId())).hasSize(1)
                .allMatch(t -> t.amount().equals(Money.of("140", "PEN")) && t.toAmount().equals(Money.of("40", "USD")));
        assertThat(all).filteredOn(t -> card.id().equals(t.accountId())).hasSize(1)
                .allMatch(t -> t.amount().equals(Money.of("20", "PEN")) && t.date().equals(LocalDate.of(2026, 11, 20)) && "Intereses".equals(t.note()));
    }

    @Test
    void rechaza_los_pagos_que_no_cuadran() {
        invalid(() -> s.payCard.pay(s.editor(), card.id(), payment(f.bank.id(), "10", "5", "18", null), null).block());   // no acepta dólares
        enable("USD", null);
        Account other = s.createAccount(s.editor(), s.card("Otra"));
        List<CardPaymentCommand> wrong = List.of(payment(f.usd.id(), "10", null, null, null), payment(other.id(), "10", null, null, null),
                payment(UUID.randomUUID(), "10", null, null, null), payment(f.bank.id(), "10", "5", null, null),
                payment(f.bank.id(), "10", null, "5", null), payment(f.bank.id(), "10", null, null, "11"));
        wrong.forEach(p -> invalid(() -> s.payCard.pay(s.editor(), card.id(), p, null).block()));
        invalid(() -> s.payCard.pay(s.editor(), card.id(), payment(f.bank.id(), "10", null, null, null), "x".repeat(92)).block());
        Expect.thrown(ForbiddenException.class, () -> s.payCard.pay(s.viewer(), card.id(), payment(f.bank.id(), "10", null, null, null), null).block());
        assertThat(movements()).isEmpty();
    }

    @Test
    void los_movimientos_de_la_tarjeta_traen_las_dos_monedas_y_los_de_la_segunda_solo_la_suya() {
        Account extra = enable("USD", null);
        f.register(f.withRate(new TransactionCommand("EXPENSE", TransactionFixture.TODAY, new BigDecimal("15"), extra.id(), null, null, null, null,
                f.food.id(), null, null, null), "3.7"));
        f.register(f.expense(TransactionFixture.TODAY, "30", card.id()));

        assertThat(movements()).hasSize(2);
        assertThat(s.transactionQuery.list(s.viewer(), new TransactionQuery(null, null, extra.id(), null, null, null, null, null, null)).block().items()).hasSize(1);
    }
}
