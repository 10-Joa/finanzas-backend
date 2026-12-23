package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.api.LedgerFacade;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.ledger.application.port.in.RegisterTransactionUseCase;
import com.finanzas.ledger.application.port.in.TransactionCommand;
import com.finanzas.ledger.domain.Transaction;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/** La puerta por la que otros módulos registran dinero: usa exactamente el mismo caso de uso que {@code POST /transactions}. */
@Service
class LedgerFacadeService implements LedgerFacade {

    private final RegisterTransactionUseCase register;
    private final TransactionAssembler assembler;

    LedgerFacadeService(RegisterTransactionUseCase register, TransactionAssembler assembler) {
        this.register = register;
        this.assembler = assembler;
    }

    @Override
    public Mono<RegisteredTransaction> registerTransaction(WorkspaceAccess access, NewTransaction t, String idempotencyKey) {
        return register.register(access, toCommand(t), idempotencyKey).map(LedgerFacadeService::toRegistered);
    }

    @Override
    public Mono<RegisteredTransaction> registerScheduled(WorkspaceAccess access, NewTransaction t, String idempotencyKey) {
        return register.registerScheduled(access, toCommand(t), idempotencyKey).map(LedgerFacadeService::toRegistered);
    }

    @Override
    public Mono<Void> checkReferences(WorkspaceAccess access, String type, UUID accountId, UUID categoryId, UUID currentCategoryId) {
        return assembler.checkReferences(access.workspaceId(), type, accountId, categoryId, currentCategoryId);
    }

    private static TransactionCommand toCommand(NewTransaction t) {
        return new TransactionCommand(t.type(), t.date(), t.amount(), t.accountId(), t.status(), t.toAccountId(),
                t.toAmount(), t.exchangeRate(), t.categoryId(), t.note(), t.projectId(), t.projectItemId());
    }

    private static RegisteredTransaction toRegistered(Transaction t) {
        return new RegisteredTransaction(t.id(), t.type().name(), t.status().name(), t.date(), t.amount().amount(),
                t.amount().currency().getCurrencyCode(), t.amountBase());
    }
}
