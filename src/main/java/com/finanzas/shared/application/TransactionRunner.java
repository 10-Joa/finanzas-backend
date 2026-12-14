package com.finanzas.shared.application;

import reactor.core.publisher.Mono;

/** Puerto de salida: ejecuta una acción dentro de una transacción de base de datos (un caso de uso = una transacción). */
public interface TransactionRunner {

    <T> Mono<T> inTransaction(Mono<T> action);
}
