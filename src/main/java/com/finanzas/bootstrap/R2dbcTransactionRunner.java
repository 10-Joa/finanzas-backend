package com.finanzas.bootstrap;

import com.finanzas.shared.application.TransactionRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.ReactiveTransactionManager;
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
}
