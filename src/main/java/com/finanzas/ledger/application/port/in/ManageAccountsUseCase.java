package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.domain.Account;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Crear, editar y borrar cuentas. Rol mínimo: EDITOR. */
public interface ManageAccountsUseCase {

    Mono<Account> create(WorkspaceAccess access, AccountCommand command);

    /** Con movimientos no cambia de moneda, ni deja de ser tarjeta o pasa a serlo (422 ACCOUNT_HAS_TRANSACTIONS). */
    Mono<Account> update(WorkspaceAccess access, UUID accountId, AccountCommand command);

    /**
     * Si la cuenta tiene movimientos se ARCHIVA (conserva su historial); si no, se borra (borrado lógico). Si la usan
     * recurrentes, cuotas o metas activos: 409 ACCOUNT_IN_USE.
     */
    Mono<Void> delete(WorkspaceAccess access, UUID accountId);

    /** Devuelve una cuenta archivada a los selectores y al total. Si no estaba archivada, la deja igual. */
    Mono<Account> restore(WorkspaceAccess access, UUID accountId);
}
