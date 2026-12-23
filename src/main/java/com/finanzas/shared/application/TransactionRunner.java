package com.finanzas.shared.application;

import reactor.core.publisher.Mono;

/** Puerto de salida: ejecuta una acción dentro de una transacción de base de datos (un caso de uso = una transacción). */
public interface TransactionRunner {

    <T> Mono<T> inTransaction(Mono<T> action);

    /**
     * Ejecuta {@code action} cuando se confirme la transacción en curso (la de fuera, si hay varias anidadas); si no hay
     * ninguna, enseguida. Si la transacción se deshace, no se ejecuta.
     */
    Mono<Void> afterCommit(Runnable action);
}
