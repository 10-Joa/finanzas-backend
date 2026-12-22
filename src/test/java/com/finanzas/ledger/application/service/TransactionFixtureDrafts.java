package com.finanzas.ledger.application.service;

import com.finanzas.ledger.domain.TransactionDraft;
import com.finanzas.ledger.domain.TransactionStatus;
import com.finanzas.ledger.domain.TransactionType;

/** Arma un borrador de egreso directamente con el dominio (sin pasar por los casos de uso). */
final class TransactionFixtureDrafts {

    private TransactionFixtureDrafts() {
    }

    static TransactionDraft expense(TransactionFixture f, String amount) {
        return new TransactionDraft(TransactionType.EXPENSE, TransactionStatus.POSTED, TransactionFixture.TODAY, TransactionFixture.n(amount),
                f.cash, null, null, null, f.food, null, null, null);
    }
}
