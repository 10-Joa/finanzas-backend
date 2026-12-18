package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.domain.Account;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Consultar cuentas. Rol mínimo: VIEWER. */
public interface ListAccountsQuery {

    /** Por defecto solo las no archivadas, en el orden en que se crearon; nunca las borradas. */
    Flux<Account> list(WorkspaceAccess access, boolean includeArchived);

    Mono<Account> get(WorkspaceAccess access, UUID accountId);
}
