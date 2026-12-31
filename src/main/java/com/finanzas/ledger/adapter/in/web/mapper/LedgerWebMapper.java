package com.finanzas.ledger.adapter.in.web.mapper;

import com.finanzas.ledger.adapter.in.web.dto.AccountBalanceResponse;
import com.finanzas.ledger.adapter.in.web.dto.AccountDeletionPreviewResponse;
import com.finanzas.ledger.adapter.in.web.dto.AccountResponse;
import com.finanzas.ledger.adapter.in.web.dto.AccountTypeResponse;
import com.finanzas.ledger.adapter.in.web.dto.CardMonthResponse;
import com.finanzas.ledger.adapter.in.web.dto.CardPaymentResponse;
import com.finanzas.ledger.adapter.in.web.dto.CardStatementResponse;
import com.finanzas.ledger.adapter.in.web.dto.CategoryResponse;
import com.finanzas.ledger.adapter.in.web.dto.ExchangeRateResponse;
import com.finanzas.ledger.adapter.in.web.dto.TransactionPageResponse;
import com.finanzas.ledger.adapter.in.web.dto.TransactionResponse;
import com.finanzas.ledger.application.port.in.AccountBalanceView;
import com.finanzas.ledger.application.port.in.AccountDeletionPreview;
import com.finanzas.ledger.application.port.in.TransactionPage;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.application.port.in.CardPayment;
import com.finanzas.ledger.domain.CardMonth;
import com.finanzas.ledger.domain.CardStatement;
import com.finanzas.ledger.domain.Category;
import com.finanzas.ledger.domain.CustomAccountType;
import com.finanzas.ledger.domain.ExchangeRate;
import com.finanzas.ledger.domain.Transaction;

/** Convierte el dominio de ledger en las respuestas del contrato. */
public final class LedgerWebMapper {

    private LedgerWebMapper() {
    }

    public static AccountResponse toResponse(Account a) {
        return new AccountResponse(a.id(), a.name(), a.type().name(), a.customTypeId(), a.currency().getCurrencyCode(),
                a.openingBalance().amount(), a.archived(), a.paymentUrl(), a.closingDay(), a.dueDay(),
                a.creditLimit() == null ? null : a.creditLimit().amount(), a.mainCardId());
    }

    public static AccountTypeResponse toResponse(CustomAccountType t) {
        return new AccountTypeResponse(t.id(), t.name());
    }

    public static AccountDeletionPreviewResponse toResponse(AccountDeletionPreview p) {
        return new AccountDeletionPreviewResponse(p.transactions(), p.affectedAccounts().stream()
                .map(a -> new AccountDeletionPreviewResponse.AffectedAccount(a.accountId(), a.name(),
                        a.change().currency().getCurrencyCode(), a.change().amount()))
                .toList());
    }

    public static CardStatementResponse toResponse(CardStatement s) {
        return new CardStatementResponse(s.period().toString(), s.closingDate(), s.dueDate(),
                s.statementAmount() == null ? null : s.statementAmount().amount(),
                s.minimumPayment() == null ? null : s.minimumPayment().amount(), s.paidAt(), s.extraAmount(),
                s.totalAmount() == null ? null : s.totalAmount().amount());
    }

    public static CardPaymentResponse toResponse(CardPayment p) {
        return new CardPaymentResponse(toResponse(p.payment()), p.extraPayment() == null ? null : toResponse(p.extraPayment()));
    }

    public static CardMonthResponse toResponse(CardMonth m) {
        CardStatement s = m.statement();
        return new CardMonthResponse(m.period().toString(), m.closingDate(), m.dueDate(), m.spent(), m.extraSpent(), m.paid(), m.extraPaid(),
                s == null || s.statementAmount() == null ? null : s.statementAmount().amount(), s == null ? null : s.extraAmount(),
                s == null || s.totalAmount() == null ? null : s.totalAmount().amount());
    }

    public static CategoryResponse toResponse(Category c) {
        return new CategoryResponse(c.id(), c.parentId(), c.name(), c.kind().name(), c.archived());
    }

    public static TransactionResponse toResponse(Transaction t) {
        return new TransactionResponse(t.id(), t.date(), t.type().name(), t.status().name(), t.amount().amount(),
                t.amount().currency().getCurrencyCode(), t.accountId(), t.toAccountId(),
                t.toAmount() == null ? null : t.toAmount().amount(), t.exchangeRate(), t.amountBase(), t.categoryId(),
                t.note(), t.projectId(), t.projectItemId(), t.createdBy().value(), t.createdAt(), t.version());
    }

    public static TransactionPageResponse toResponse(TransactionPage page) {
        return new TransactionPageResponse(page.items().stream().map(LedgerWebMapper::toResponse).toList(), page.nextCursor());
    }

    public static ExchangeRateResponse toResponse(ExchangeRate r) {
        return new ExchangeRateResponse(r.id(), r.from().getCurrencyCode(), r.to().getCurrencyCode(), r.date(), r.rate(),
                r.source().name());
    }

    public static AccountBalanceResponse toResponse(AccountBalanceView v) {
        return new AccountBalanceResponse(v.balance().accountId(), v.balance().name(), v.balance().type().name(),
                v.balance().customTypeId(), v.balance().balance().currency().getCurrencyCode(), v.balance().balance().amount(),
                v.balanceBase() == null ? null : v.balanceBase().amount(),
                v.balance().debt() == null ? null : v.balance().debt().amount());
    }
}
