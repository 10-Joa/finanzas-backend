package com.finanzas.ledger.application.service;

import com.finanzas.ledger.api.TransactionPostedEvent;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.application.DomainEventPublisher;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Publica los eventos de movimientos una vez confirmada la transacción. Un fallo del oyente no deshace lo guardado. */
final class TransactionEvents {

    private static final Logger log = LoggerFactory.getLogger(TransactionEvents.class);

    private TransactionEvents() {
    }

    static void posted(DomainEventPublisher events, Clock clock, Transaction t) {
        try {
            events.publish(new TransactionPostedEvent(t.workspaceId(), t.id(), t.type().name(), t.date(),
                    t.amount().amount(), t.amount().currency().getCurrencyCode(), t.accountId(), t.toAccountId(),
                    t.categoryId(), t.createdBy(), clock.instant()));
        } catch (RuntimeException e) {
            log.error("No se pudo procesar TransactionPostedEvent workspace={} movimiento={}",
                    t.workspaceId().value(), t.id(), e);
        }
    }
}
