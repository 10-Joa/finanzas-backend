package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.domain.Account;
import java.math.BigDecimal;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Que una tarjeta acepte también compras en otra moneda. Rol mínimo: EDITOR. */
public interface ManageExtraCurrencyUseCase {

    /**
     * Crea la cuenta de la segunda moneda, o la reactiva si estaba archivada. {@code openingBalance} (opcional) es su saldo
     * inicial: negativo si ya se debía algo.
     */
    Mono<Account> enable(WorkspaceAccess access, UUID cardId, String currency, BigDecimal openingBalance);
}
