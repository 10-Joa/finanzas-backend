package com.finanzas.ledger.adapter.in.web;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.adapter.in.web.dto.AccountBalanceResponse;
import com.finanzas.ledger.adapter.in.web.dto.AccountDeletionPreviewResponse;
import com.finanzas.ledger.adapter.in.web.dto.AccountRequest;
import com.finanzas.ledger.adapter.in.web.dto.AccountResponse;
import com.finanzas.ledger.adapter.in.web.dto.CardStatementResponse;
import com.finanzas.ledger.adapter.in.web.dto.StatementRequest;
import com.finanzas.ledger.adapter.in.web.mapper.LedgerWebMapper;
import com.finanzas.ledger.application.port.in.AccountCommand;
import com.finanzas.ledger.application.port.in.GetAccountBalancesQuery;
import com.finanzas.ledger.application.port.in.ListAccountsQuery;
import com.finanzas.ledger.application.port.in.ManageAccountsUseCase;
import com.finanzas.ledger.application.port.in.ManageStatementsUseCase;
import com.finanzas.ledger.application.port.in.PurgeAccountUseCase;
import com.finanzas.ledger.application.port.in.StatementCommand;
import com.finanzas.shared.web.CurrentWorkspace;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Adaptador de entrada HTTP de cuentas y estados de tarjeta. El espacio sale de {@code @CurrentWorkspace} (la membresía
 * que comprobó el filtro de X-Workspace-Id), nunca de un dato del cliente; el rol lo exige cada caso de uso.
 */
@RestController
@RequestMapping("/api/v1/accounts")
class AccountController {

    private final ManageAccountsUseCase manage;
    private final ListAccountsQuery query;
    private final ManageStatementsUseCase statements;
    private final GetAccountBalancesQuery balances;
    private final PurgeAccountUseCase purge;

    AccountController(ManageAccountsUseCase manage, ListAccountsQuery query, ManageStatementsUseCase statements,
                      GetAccountBalancesQuery balances, PurgeAccountUseCase purge) {
        this.manage = manage;
        this.query = query;
        this.statements = statements;
        this.balances = balances;
        this.purge = purge;
    }

    @GetMapping
    Flux<AccountResponse> list(@CurrentWorkspace WorkspaceAccess access,
                               @RequestParam(defaultValue = "false") boolean includeArchived) {
        return query.list(access, includeArchived).map(LedgerWebMapper::toResponse);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Mono<AccountResponse> create(@CurrentWorkspace WorkspaceAccess access, @Valid @RequestBody AccountRequest body) {
        return manage.create(access, toCommand(body)).map(LedgerWebMapper::toResponse);
    }

    /** La ruta literal /balances tiene prioridad sobre /{accountId}. */
    @GetMapping("/balances")
    Flux<AccountBalanceResponse> balances(@CurrentWorkspace WorkspaceAccess access) {
        return balances.balances(access).map(LedgerWebMapper::toResponse);
    }

    @GetMapping("/{accountId}")
    Mono<AccountResponse> get(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID accountId) {
        return query.get(access, accountId).map(LedgerWebMapper::toResponse);
    }

    @PutMapping("/{accountId}")
    Mono<AccountResponse> update(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID accountId,
                                 @Valid @RequestBody AccountRequest body) {
        return manage.update(access, accountId, toCommand(body)).map(LedgerWebMapper::toResponse);
    }

    @DeleteMapping("/{accountId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> delete(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID accountId,
                      @RequestParam(defaultValue = "false") boolean withTransactions) {
        return withTransactions ? purge.purge(access, accountId) : manage.delete(access, accountId);
    }

    @GetMapping("/{accountId}/deletion-preview")
    Mono<AccountDeletionPreviewResponse> previewDeletion(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID accountId) {
        return purge.preview(access, accountId).map(LedgerWebMapper::toResponse);
    }

    @PostMapping("/{accountId}/restore")
    Mono<AccountResponse> restore(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID accountId) {
        return manage.restore(access, accountId).map(LedgerWebMapper::toResponse);
    }

    @GetMapping("/{accountId}/statements")
    Flux<CardStatementResponse> listStatements(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID accountId) {
        return statements.list(access, accountId).map(LedgerWebMapper::toResponse);
    }

    @PutMapping("/{accountId}/statements/{period}")
    Mono<CardStatementResponse> upsertStatement(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID accountId,
                                                @PathVariable String period, @Valid @RequestBody StatementRequest body) {
        return statements.upsert(access, accountId, period, new StatementCommand(body.closingDate(), body.dueDate(),
                        body.statementAmount(), body.minimumPayment()))
                .map(LedgerWebMapper::toResponse);
    }

    private static AccountCommand toCommand(AccountRequest body) {
        return new AccountCommand(body.name(), body.type(), body.customTypeId(), body.currency(), body.openingBalance(),
                body.paymentUrl(), body.closingDay(), body.dueDay(), body.creditLimit());
    }
}
