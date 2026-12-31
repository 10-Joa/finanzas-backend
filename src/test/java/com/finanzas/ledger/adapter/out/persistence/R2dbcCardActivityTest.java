package com.finanzas.ledger.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.domain.AccountType;
import com.finanzas.ledger.domain.CardDay;
import com.finanzas.ledger.domain.CardStatement;
import com.finanzas.ledger.domain.StatementPeriod;
import com.finanzas.ledger.domain.TransactionFilter;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.PostgresDatabase;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.core.DatabaseClient;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class R2dbcCardActivityTest {

    private static final DatabaseClient DB = PostgresDatabase.client();
    private static final LocalDate FROM = LocalDate.of(2026, 11, 21);

    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final UUID user = UUID.randomUUID();
    private final UUID category = UUID.randomUUID();
    private final R2dbcAccountRepository accounts = new R2dbcAccountRepository(DB);
    private final Account card = account("Visa", AccountType.CREDIT_CARD, "PEN");
    private final Account extra = Account.extraCurrency(card, Money.of("-5", "USD"));
    private final Account bank = account("Banco", AccountType.SAVINGS, "PEN");
    private final Account dollars = account("Dólares", AccountType.SAVINGS, "USD");

    private Account account(String name, AccountType type, String currency) {
        return Account.create(ws, name, type, null, Money.of("0", currency), null, null, null, null);
    }

    private static void sql(String statement) {
        DB.sql(statement).fetch().rowsUpdated().block();
    }

    @BeforeEach
    void seed() {
        sql("INSERT INTO workspaces (id, name, base_currency, timezone) VALUES ('" + ws.value() + "', 'Hogar', 'PEN', 'America/Lima')");
        sql("INSERT INTO users (id, email, password_hash, name) VALUES ('" + user + "', '" + user + "@correo.com', 'h', 'Ana')");
        sql("INSERT INTO categories (id, workspace_id, name, kind) VALUES ('" + category + "', '" + ws.value() + "', 'Varios', 'EXPENSE')");
        List.of(card, extra, bank, dollars).forEach(a -> accounts.save(a).block());
    }

    private void move(String type, String date, String amount, Account from, Account to, String arrives, String status) {
        sql("INSERT INTO transactions (id, workspace_id, created_by, type, date, amount, account_id, to_account_id, to_amount, category_id, exchange_rate, amount_base, status) VALUES ('"
                + UUID.randomUUID() + "', '" + ws.value() + "', '" + user + "', '" + type + "', '" + date + "', " + amount + ", '" + from.id() + "', "
                + (to == null ? "NULL" : "'" + to.id() + "'") + ", " + arrives + ", " + (to == null ? "'" + category + "'" : "NULL") + ", 1, " + amount
                + ", '" + status + "')");
    }

    private static void assertDay(CardDay day, String date, String spent, String extraSpent, String paid, String extraPaid) {
        assertThat(day.date()).isEqualTo(LocalDate.parse(date));
        assertThat(day.spent()).isEqualByComparingTo(spent);
        assertThat(day.extraSpent()).isEqualByComparingTo(extraSpent);
        assertThat(day.paid()).isEqualByComparingTo(paid);
        assertThat(day.extraPaid()).isEqualByComparingTo(extraPaid);
    }

    @Test
    void suma_por_dia_lo_gastado_y_lo_pagado_en_cada_moneda() {
        move("EXPENSE", "2026-11-20", "999", card, null, "NULL", "POSTED");   // antes de lo pedido
        move("EXPENSE", "2026-12-01", "100", card, null, "NULL", "POSTED");
        move("EXPENSE", "2026-12-01", "30", card, null, "NULL", "POSTED");
        move("EXPENSE", "2026-12-01", "15", extra, null, "NULL", "POSTED");
        move("EXPENSE", "2026-12-01", "500", card, null, "NULL", "PLANNED");
        move("EXPENSE", "2026-12-01", "500", bank, null, "NULL", "POSTED");
        move("TRANSFER", "2026-12-05", "120", bank, card, "NULL", "POSTED");
        move("TRANSFER", "2026-12-05", "37", bank, extra, "10", "POSTED");      // cuesta 37 soles
        move("TRANSFER", "2026-12-05", "5", dollars, extra, "NULL", "POSTED");
        move("TRANSFER", "2026-12-05", "8", card, extra, "2", "POSTED");        // de una deuda a la otra
        move("TRANSFER", "2026-12-05", "3", extra, card, "11", "POSTED");       // y al revés

        List<CardDay> days = new R2dbcCardActivity(DB).findDays(card, extra.id(), FROM).collectList().block();

        assertThat(days).hasSize(2);
        assertDay(days.get(0), "2026-12-01", "130", "15", "0", "0");
        assertDay(days.get(1), "2026-12-05", "0", "0", "157", "5");
        assertThat(new R2dbcCardActivity(DB).findDays(card, null, FROM).collectList().block().get(0).spent()).isEqualByComparingTo("130");
        assertThat(new R2dbcTransactionRepository(DB).findPage(ws, new TransactionFilter(null, null, card.id(), extra.id(), null, null, null, null), null, 50)
                .count().block()).isEqualTo(10);
        assertThat(new R2dbcTransactionRepository(DB).findPage(ws, new TransactionFilter(null, null, card.id(), null, null, null, null, null), null, 50)
                .count().block()).isEqualTo(7);
    }

    @Test
    void la_segunda_moneda_y_el_total_del_estado_se_guardan_y_se_leen() {
        assertThat(accounts.findExtraOf(ws, card.id()).block()).isEqualTo(extra);
        assertThat(accounts.findExtraOf(ws, bank.id()).block()).isNull();
        assertThat(accounts.findExtraOf(new WorkspaceId(UUID.randomUUID()), card.id()).block()).isNull();

        R2dbcCardStatementRepository statements = new R2dbcCardStatementRepository(DB);
        CardStatement statement = CardStatement.of(card, StatementPeriod.parse("2026-12"), LocalDate.of(2026, 12, 20), LocalDate.of(2027, 1, 5),
                new BigDecimal("850.00"), null, null);
        statements.upsert(ws, statement).block();
        CardStatement full = statement.withExtra(new BigDecimal("40.00"), new BigDecimal("1010.00"), card.currency());
        statements.upsert(ws, full).block();
        assertThat(statements.findByAccount(ws, card.id()).blockFirst()).isEqualTo(full);
    }
}
