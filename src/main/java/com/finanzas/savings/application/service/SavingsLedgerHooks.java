package com.finanzas.savings.application.service;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.api.AccountUsageContributor;
import com.finanzas.ledger.api.LedgerFacade;
import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.ledger.api.TransactionDeletionParticipant;
import com.finanzas.ledger.api.TransactionOwner;
import com.finanzas.ledger.api.TransactionUpdateParticipant;
import com.finanzas.savings.application.port.out.ContributionRepository;
import com.finanzas.savings.application.port.out.GoalRepository;
import com.finanzas.savings.domain.SavingsGoal;
import com.finanzas.shared.domain.Language;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Lo que ledger pregunta o avisa a este módulo: la cuenta de ahorro de una meta abierta no se puede borrar, y el aporte
 * sigue a su transferencia cuando alguien la corrige o la borra desde los movimientos.
 */
@Component
class SavingsLedgerHooks implements AccountUsageContributor, TransactionDeletionParticipant, TransactionUpdateParticipant,
        TransactionOwner {

    private final GoalRepository goals;
    private final ContributionRepository contributions;
    private final LedgerFacade ledger;
    private final Clock clock;

    SavingsLedgerHooks(GoalRepository goals, ContributionRepository contributions, LedgerFacade ledger, Clock clock) {
        this.goals = goals;
        this.contributions = contributions;
        this.ledger = ledger;
        this.clock = clock;
    }

    @Override
    public Mono<Boolean> isAccountInUse(WorkspaceId workspaceId, UUID accountId) {
        return goals.existsOpenWithAccount(workspaceId, accountId);
    }

    @Override
    public Mono<Boolean> owns(WorkspaceId workspaceId, UUID transactionId, String idempotencyKey) {
        return contributions.existsForTransaction(workspaceId, transactionId);
    }

    @Override
    public Mono<Void> onTransactionDeleted(WorkspaceAccess access, UUID transactionId) {
        return contributions.markDeletedByTransaction(access.workspaceId(), transactionId, clock.instant());
    }

    @Override
    public Mono<Void> onTransactionUpdated(WorkspaceAccess access, RegisteredTransaction movement) {
        WorkspaceId ws = access.workspaceId();
        return contributions.findByTransaction(ws, movement.id()).flatMap(contribution ->
                goals.findById(ws, contribution.goalId()).flatMap(goal -> {
                    if (!"TRANSFER".equals(movement.type())) {
                        throw new ValidationException("type", "Es el aporte de una meta: bórralo si no fue una transferencia");
                    }
                    if (!"POSTED".equals(movement.status())) {
                        throw new ValidationException("status", "Es el aporte de una meta: no puede volver a pendiente");
                    }
                    boolean withdrawal = contribution.isWithdrawal();
                    UUID savings = withdrawal ? movement.accountId() : movement.toAccountId();
                    BigDecimal moved = withdrawal || movement.toAmount() == null ? movement.amount() : movement.toAmount();
                    return ledger.findAccount(access, savings)
                            .flatMap(account -> SavingsAccounts.check(account, goal, withdrawal ? "accountId" : "toAccountId"))
                            .then(Mono.defer(() -> contributions.update(ws,
                                    contribution.corrected(movement.date(), moved, note(movement, goal, withdrawal)))));
                }));
    }

    /** La de la transferencia, salvo la que se le puso sola por no escribir ninguna. */
    private static String note(RegisteredTransaction movement, SavingsGoal goal, boolean withdrawal) {
        boolean automatic = Stream.of(Language.values())
                .anyMatch(language -> ContributionsService.automaticNote(goal, withdrawal, language).equals(movement.note()));
        return automatic ? null : movement.note();
    }
}
