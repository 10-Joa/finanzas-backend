package com.finanzas.imports.application.port.in;

import reactor.core.publisher.Mono;

/** @param content se carga en memoria al suscribirse: antes hay que tener turno (ver {@code ImportsService}) */
public record UploadedFile(String name, Mono<byte[]> content) {
}
