package com.finanzas.ledger.api;

import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Punto de extensión para que otros módulos digan si una cuenta les sirve: ledger no puede depender de ellos, así que
 * cada módulo posterior (recurring, installments, savings) implementa esta interfaz y ledger inyecta todas las que
 * existan. Si alguna responde true, la cuenta no se puede borrar ni archivar (409 {@code ACCOUNT_IN_USE}).
 */
public interface AccountUsageContributor {

    /** ¿La usan reglas recurrentes, planes de cuotas o metas activos de este espacio? */
    Mono<Boolean> isAccountInUse(WorkspaceId workspaceId, UUID accountId);
}
