package com.finanzas.ledger.adapter.in.web;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.adapter.in.web.dto.TransactionPageResponse;
import com.finanzas.ledger.adapter.in.web.dto.TransactionRequest;
import com.finanzas.ledger.adapter.in.web.dto.TransactionResponse;
import com.finanzas.ledger.adapter.in.web.mapper.LedgerWebMapper;
import com.finanzas.ledger.application.port.in.ConfirmTransactionUseCase;
import com.finanzas.ledger.application.port.in.DeleteTransactionUseCase;
import com.finanzas.ledger.application.port.in.ListTransactionsQuery;
import com.finanzas.ledger.application.port.in.RegisterTransactionUseCase;
import com.finanzas.ledger.application.port.in.RestoreTransactionUseCase;
import com.finanzas.ledger.application.port.in.TransactionCommand;
import com.finanzas.ledger.application.port.in.TransactionQuery;
import com.finanzas.ledger.application.port.in.UpdateTransactionUseCase;
import com.finanzas.shared.web.CurrentWorkspace;
import com.finanzas.shared.web.IdempotencyKeys;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Adaptador de entrada HTTP de movimientos. El espacio sale de {@code @CurrentWorkspace}; el rol lo exige cada caso de
 * uso (leer: VIEWER; registrar, editar, borrar y confirmar: EDITOR).
 */
@RestController
@RequestMapping("/api/v1/transactions")
class TransactionController {

    private final RegisterTransactionUseCase register;
    private final UpdateTransactionUseCase update;
    private final DeleteTransactionUseCase delete;
    private final ConfirmTransactionUseCase confirm;
    private final RestoreTransactionUseCase restore;
    private final ListTransactionsQuery query;

    TransactionController(RegisterTransactionUseCase register, UpdateTransactionUseCase update,
                          DeleteTransactionUseCase delete, ConfirmTransactionUseCase confirm,
                          RestoreTransactionUseCase restore, ListTransactionsQuery query) {
        this.register = register;
        this.update = update;
        this.delete = delete;
        this.confirm = confirm;
        this.restore = restore;
        this.query = query;
    }

    @GetMapping
    Mono<TransactionPageResponse> list(@CurrentWorkspace WorkspaceAccess access,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                       @RequestParam(required = false) UUID accountId,
                                       @RequestParam(required = false) UUID categoryId,
                                       @RequestParam(required = false) UUID projectId,
                                       @RequestParam(required = false) String type,
                                       @RequestParam(required = false) String status,
                                       @RequestParam(required = false) String cursor,
                                       @RequestParam(required = false) Integer limit) {
        return query.list(access, new TransactionQuery(from, to, accountId, categoryId, projectId, type, status, cursor, limit))
                .map(LedgerWebMapper::toResponse);
    }

    /** {@code Idempotency-Key} (opcional): un reintento con la misma clave y el mismo cuerpo devuelve el original. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Mono<TransactionResponse> create(@CurrentWorkspace WorkspaceAccess access,
                                     @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
                                     @Valid @RequestBody TransactionRequest body) {
        return register.register(access, toCommand(body), IdempotencyKeys.fromClient(idempotencyKey)).map(LedgerWebMapper::toResponse);
    }

    @GetMapping("/{transactionId}")
    Mono<TransactionResponse> get(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID transactionId) {
        return query.get(access, transactionId).map(LedgerWebMapper::toResponse);
    }

    @PutMapping("/{transactionId}")
    Mono<TransactionResponse> update(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID transactionId,
                                     @Valid @RequestBody TransactionRequest body) {
        return update.update(access, transactionId, toCommand(body), body.version()).map(LedgerWebMapper::toResponse);
    }

    @DeleteMapping("/{transactionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> delete(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID transactionId) {
        return delete.delete(access, transactionId);
    }

    @PostMapping("/{transactionId}/confirm")
    Mono<TransactionResponse> confirm(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID transactionId) {
        return confirm.confirm(access, transactionId).map(LedgerWebMapper::toResponse);
    }

    @PostMapping("/{transactionId}/restore")
    Mono<TransactionResponse> restore(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID transactionId) {
        return restore.restore(access, transactionId).map(LedgerWebMapper::toResponse);
    }

    private static TransactionCommand toCommand(TransactionRequest b) {
        return new TransactionCommand(b.type(), b.date(), b.amount(), b.accountId(), b.status(), b.toAccountId(),
                b.toAmount(), b.exchangeRate(), b.categoryId(), b.note(), b.projectId(), b.projectItemId());
    }
}
