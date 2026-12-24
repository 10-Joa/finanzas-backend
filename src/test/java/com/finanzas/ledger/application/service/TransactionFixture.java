package com.finanzas.ledger.application.service;

import com.finanzas.ledger.application.port.in.AccountCommand;
import com.finanzas.ledger.application.port.in.CategoryCommand;
import com.finanzas.ledger.application.port.in.TransactionCommand;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.domain.Category;
import com.finanzas.ledger.domain.Transaction;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Datos de partida para probar movimientos: tres cuentas (efectivo y banco en PEN, banco en USD) y dos categorías. «Hoy» es 2026-12-07. */
class TransactionFixture {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 7);

    final LedgerScenario s = new LedgerScenario();
    final Account cash = s.createAccount(s.editor(), s.cash("Mi efectivo"));
    final Account bank = s.createAccount(s.editor(), new AccountCommand("Interbank", "SAVINGS", null, "PEN", new BigDecimal("100"), null, null, null, null));
    final Account usd = s.createAccount(s.editor(), new AccountCommand("Interbank USD", "SAVINGS", null, "USD", new BigDecimal("50"), null, null, null, null));
    final Category food = s.manageCategories.create(s.editor(), new CategoryCommand("Comida", "EXPENSE", null)).block();
    final Category salary = s.manageCategories.create(s.editor(), new CategoryCommand("Sueldo", "INCOME", null)).block();

    static BigDecimal n(String value) {
        return new BigDecimal(value);
    }

    TransactionCommand expense(String amount) {
        return expense(TODAY, amount, cash.id());
    }

    TransactionCommand expense(LocalDate date, String amount, UUID accountId) {
        return new TransactionCommand("EXPENSE", date, n(amount), accountId, null, null, null, null, food.id(), null, null, null);
    }

    TransactionCommand income(String amount) {
        return new TransactionCommand("INCOME", TODAY, n(amount), bank.id(), null, null, null, null, salary.id(), null, null, null);
    }

    TransactionCommand transfer(String amount, UUID from, UUID to, String toAmount) {
        return new TransactionCommand("TRANSFER", TODAY, n(amount), from, null, to, toAmount == null ? null : n(toAmount), null, null, null, null, null);
    }

    TransactionCommand withStatus(TransactionCommand c, String status) {
        return new TransactionCommand(c.type(), c.date(), c.amount(), c.accountId(), status, c.toAccountId(), c.toAmount(),
                c.exchangeRate(), c.categoryId(), c.note(), c.projectId(), c.projectItemId());
    }

    TransactionCommand withRate(TransactionCommand c, String rate) {
        return new TransactionCommand(c.type(), c.date(), c.amount(), c.accountId(), c.status(), c.toAccountId(), c.toAmount(),
                rate == null ? null : n(rate), c.categoryId(), c.note(), c.projectId(), c.projectItemId());
    }

    Transaction register(TransactionCommand command) {
        return s.register.register(s.editor(), command, null).block();
    }
}
