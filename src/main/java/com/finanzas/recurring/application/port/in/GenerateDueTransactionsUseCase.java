package com.finanzas.recurring.application.port.in;

import reactor.core.publisher.Mono;

/** Genera los movimientos de todas las reglas que ya tocan, en todos los espacios. Se puede repetir sin duplicar. */
public interface GenerateDueTransactionsUseCase {

    /** Cuántos meses de reglas quedaron al día. Una regla que falla no detiene a las demás. */
    Mono<Integer> generateDue();
}
