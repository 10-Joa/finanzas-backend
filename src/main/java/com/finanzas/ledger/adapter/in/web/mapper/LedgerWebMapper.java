package com.finanzas.ledger.adapter.in.web.mapper;

import com.finanzas.ledger.adapter.in.web.dto.AccountResponse;
import com.finanzas.ledger.adapter.in.web.dto.CardStatementResponse;
import com.finanzas.ledger.adapter.in.web.dto.CategoryResponse;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.domain.CardStatement;
import com.finanzas.ledger.domain.Category;

/** Convierte el dominio de ledger en las respuestas del contrato. */
public final class LedgerWebMapper {

    private LedgerWebMapper() {
    }

    public static AccountResponse toResponse(Account a) {
        return new AccountResponse(a.id(), a.name(), a.type().name(), a.currency().getCurrencyCode(),
                a.openingBalance().amount(), a.archived(), a.paymentUrl(), a.closingDay(), a.dueDay(),
                a.creditLimit() == null ? null : a.creditLimit().amount());
    }

    public static CardStatementResponse toResponse(CardStatement s) {
        return new CardStatementResponse(s.period().toString(), s.closingDate(), s.dueDate(),
                s.statementAmount() == null ? null : s.statementAmount().amount(),
                s.minimumPayment() == null ? null : s.minimumPayment().amount(), s.paidAt());
    }

    public static CategoryResponse toResponse(Category c) {
        return new CategoryResponse(c.id(), c.parentId(), c.name(), c.kind().name(), c.archived());
    }
}
