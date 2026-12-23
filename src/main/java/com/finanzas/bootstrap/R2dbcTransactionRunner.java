package com.finanzas.bootstrap;

import com.finanzas.shared.application.TransactionRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.NoTransactionException;
import org.springframework.transaction.ReactiveTransactionManager;
import org.springframework.transaction.reactive.TransactionSynchronization;
import org.springframework.transaction.reactive.TransactionSynchronizationManager;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

/** Adaptador: ejecuta la acción dentro de una transacción R2DBC. */
@Component
class R2dbcTransactionRunner implements TransactionRunner {

    private final TransactionalOperator operator;

    R2dbcTransactionRunner(ReactiveTransactionManager transactionManager) {
        this.operator = TransactionalOperator.create(transactionManager);
    }

    @Override
    public <T> Mono<T> inTransaction(Mono<T> action) {
        return operator.transactional(action);
    }

    @Override
    public Mono<Void> afterCommit(Runnable action) {
        return TransactionSynchronizationManager.forCurrentTransaction()
                .filter(TransactionSynchronizationManager::isSynchronizationActive)
                .onErrorResume(NoTransactionException.class, none -> Mono.empty())
                .map(manager -> {
                    manager.registerSynchronization(new TransactionSynchronization() {
                        @Override
                        public Mono<Void> afterCommit() {
                            return Mono.fromRunnable(action);
                        }
                    });
                    return true;
                })
                .switchIfEmpty(Mono.fromSupplier(() -> {
                    action.run();
                    return true;
                }))
                .then();
    }
}
