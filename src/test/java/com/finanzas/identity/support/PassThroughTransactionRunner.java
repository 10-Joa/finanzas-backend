package com.finanzas.identity.support;

import com.finanzas.shared.application.TransactionRunner;
import reactor.core.publisher.Mono;

/** Sin transacción real: ejecuta la acción tal cual. */
public class PassThroughTransactionRunner implements TransactionRunner {

    @Override
    public <T> Mono<T> inTransaction(Mono<T> action) {
        return action;
    }

    @Override
    public Mono<Void> afterCommit(Runnable action) {
        return Mono.fromRunnable(action);
    }
}
