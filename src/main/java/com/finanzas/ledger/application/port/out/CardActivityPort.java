package com.finanzas.ledger.application.port.out;

import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.domain.CardDay;
import java.time.LocalDate;
import java.util.UUID;
import reactor.core.publisher.Flux;

/** Puerto de salida: compras y pagos de una tarjeta por día, desde {@code from}. Solo lo ya hecho (POSTED) y sin borrar. */
public interface CardActivityPort {

    /** @param extraId la cuenta de su segunda moneda, o null */
    Flux<CardDay> findDays(Account card, UUID extraId, LocalDate from);
}
