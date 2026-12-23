package com.finanzas.imports.application.service;

import com.finanzas.imports.application.port.out.ImportRepository;
import com.finanzas.ledger.api.TransactionOwner;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Un movimiento importado se restaura como cualquier otro, salvo que se deshiciera su lote: el lote quedaría deshecho a
 * medias y ya no habría forma de borrarlo junto con él.
 */
@Service
class ImportedTransactions implements TransactionOwner {

    private final ImportRepository imports;

    ImportedTransactions(ImportRepository imports) {
        this.imports = imports;
    }

    @Override
    public Mono<Boolean> owns(WorkspaceId workspaceId, UUID transactionId, String idempotencyKey) {
        return imports.createdByUndone(workspaceId, transactionId);
    }
}
