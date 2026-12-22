package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.application.port.in.ListTransactionsQuery;
import com.finanzas.ledger.application.port.in.TransactionPage;
import com.finanzas.ledger.application.port.in.TransactionQuery;
import com.finanzas.ledger.application.port.out.TransactionRepository;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.ledger.domain.TransactionCursor;
import com.finanzas.ledger.domain.TransactionFilter;
import com.finanzas.ledger.domain.TransactionStatus;
import com.finanzas.ledger.domain.TransactionType;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class TransactionQueryService implements ListTransactionsQuery {

    private final TransactionRepository transactions;

    TransactionQueryService(TransactionRepository transactions) {
        this.transactions = transactions;
    }

    /** Pide uno de más para saber si hay otra página sin hacer otra consulta. */
    @Override
    public Mono<TransactionPage> list(WorkspaceAccess access, TransactionQuery query) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            int limit = limit(query.limit());
            TransactionFilter filter = new TransactionFilter(query.from(), query.to(), query.accountId(),
                    query.categoryId(), query.projectId(), TransactionType.parseOptional(query.type(), "type"),
                    TransactionStatus.parseOptional(query.status(), "status"));
            TransactionCursor after = query.cursor() == null || query.cursor().isBlank()
                    ? null : TransactionCursor.decode(query.cursor());
            return transactions.findPage(access.workspaceId(), filter, after, limit + 1).collectList().map(found -> {
                if (found.size() <= limit) {
                    return new TransactionPage(found, null);
                }
                List<Transaction> items = found.subList(0, limit);
                return new TransactionPage(List.copyOf(items), TransactionCursor.of(items.get(limit - 1)).encode());
            });
        });
    }

    @Override
    public Mono<Transaction> get(WorkspaceAccess access, UUID transactionId) {
        return Mono.defer(() -> Mono.just(RoleGuard.require(access, WorkspaceRole.VIEWER)))
                .flatMap(allowed -> transactions.findById(access.workspaceId(), transactionId))
                .switchIfEmpty(Mono.error(() -> new NotFoundException("El movimiento")));
    }

    private static int limit(Integer requested) {
        if (requested == null) {
            return TransactionQuery.DEFAULT_LIMIT;
        }
        if (requested < 1 || requested > TransactionQuery.MAX_LIMIT) {
            throw new ValidationException("limit", "El límite debe estar entre 1 y " + TransactionQuery.MAX_LIMIT);
        }
        return requested;
    }
}
