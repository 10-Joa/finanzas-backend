package com.finanzas.installments.application.service;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.installments.application.port.out.InstallmentPlanRepository;
import com.finanzas.installments.domain.PaymentKeys;
import com.finanzas.ledger.api.AccountUsageContributor;
import com.finanzas.ledger.api.LedgerFacade;
import com.finanzas.ledger.api.TransactionDeletionParticipant;
import com.finanzas.ledger.api.TransactionOwner;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Lo que ledger pregunta o avisa a este módulo: una tarjeta con planes activos no se puede borrar, y si se borra el
 * movimiento con que se pagaron una o varias cuotas, vuelven a pendientes y sus intereses se borran también. La compra de un
 * plan activo no se puede borrar: quedarían cuotas de algo que ya no figura como comprado.
 */
@Component
class InstallmentsLedgerHooks implements AccountUsageContributor, TransactionDeletionParticipant,
        TransactionOwner {

    private final InstallmentPlanRepository plans;
    private final LedgerFacade ledger;

    InstallmentsLedgerHooks(InstallmentPlanRepository plans, LedgerFacade ledger) {
        this.plans = plans;
        this.ledger = ledger;
    }

    @Override
    public Mono<Boolean> isAccountInUse(WorkspaceId workspaceId, UUID accountId) {
        return plans.existsActiveWithCard(workspaceId, accountId);
    }

    @Override
    public Mono<Boolean> owns(WorkspaceId workspaceId, UUID transactionId, String idempotencyKey) {
        return Mono.just(idempotencyKey != null && idempotencyKey.startsWith(PaymentKeys.PREFIX));
    }

    @Override
    public Mono<Void> onTransactionDeleted(WorkspaceAccess access, UUID transactionId) {
        return plans.existsWithPurchase(access.workspaceId(), transactionId).flatMap(isPurchase -> isPurchase
                ? Mono.error(new ConflictException("TRANSACTION_IN_USE",
                        "Es la compra de un plan de cuotas. Si fue un error, borra primero los pagos de sus cuotas y después el plan"))
                : reopen(access, transactionId).then(Mono.defer(() -> plans.forgetInterest(access.workspaceId(), transactionId))));
    }

    private Mono<Void> reopen(WorkspaceAccess access, UUID transactionId) {
        return plans.reopenPaidWith(access.workspaceId(), transactionId).collectList()
                .filter(reopened -> !reopened.isEmpty())
                .flatMap(reopened -> ledger.deleteByIdempotencyKey(access, PayInstallmentService.interestKey(transactionId))
                        .thenMany(Flux.fromIterable(reopened).filter(one -> one.interestTransactionId() != null))
                        .concatMap(one -> ledger.deleteTransaction(access, one.interestTransactionId()))
                        .then());
    }
}
