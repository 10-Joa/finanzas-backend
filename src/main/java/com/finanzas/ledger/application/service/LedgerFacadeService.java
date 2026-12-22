package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.api.LedgerFacade;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.ledger.application.port.in.RegisterTransactionUseCase;
import com.finanzas.ledger.application.port.in.TransactionCommand;
import com.finanzas.ledger.domain.Transaction;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/** La puerta por la que otros módulos registran dinero: usa exactamente el mismo caso de uso que {@code POST /transactions}. */
@Service
class LedgerFacadeService implements LedgerFacade {

    private final RegisterTransactionUseCase register;

    LedgerFacadeService(RegisterTransactionUseCase register) {
        this.register = register;
    }

    @Override
    public Mono<RegisteredTransaction> registerTransaction(WorkspaceAccess access, NewTransaction t, String idempotencyKey) {
        return register.register(access, new TransactionCommand(t.type(), t.date(), t.amount(), t.accountId(), t.status(),
                        t.toAccountId(), t.toAmount(), t.exchangeRate(), t.categoryId(), t.note(), t.projectId(),
                        t.projectItemId()), idempotencyKey)
                .map(LedgerFacadeService::toRegistered);
    }

    private static RegisteredTransaction toRegistered(Transaction t) {
        return new RegisteredTransaction(t.id(), t.type().name(), t.status().name(), t.date(), t.amount().amount(),
                t.amount().currency().getCurrencyCode(), t.amountBase());
    }
}
