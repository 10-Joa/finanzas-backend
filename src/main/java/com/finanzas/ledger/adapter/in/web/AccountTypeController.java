package com.finanzas.ledger.adapter.in.web;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.adapter.in.web.dto.AccountTypeRequest;
import com.finanzas.ledger.adapter.in.web.dto.AccountTypeResponse;
import com.finanzas.ledger.adapter.in.web.mapper.LedgerWebMapper;
import com.finanzas.ledger.application.port.in.ManageAccountTypesUseCase;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de entrada HTTP de los tipos de cuenta propios. El rol lo exige cada caso de uso. */
@RestController
@RequestMapping("/api/v1/account-types")
class AccountTypeController {

    private final ManageAccountTypesUseCase types;

    AccountTypeController(ManageAccountTypesUseCase types) {
        this.types = types;
    }

    @GetMapping
    Flux<AccountTypeResponse> list(@CurrentWorkspace WorkspaceAccess access) {
        return types.list(access).map(LedgerWebMapper::toResponse);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Mono<AccountTypeResponse> create(@CurrentWorkspace WorkspaceAccess access, @Valid @RequestBody AccountTypeRequest body) {
        return types.create(access, body.name()).map(LedgerWebMapper::toResponse);
    }

    @PutMapping("/{typeId}")
    Mono<AccountTypeResponse> rename(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID typeId,
                                     @Valid @RequestBody AccountTypeRequest body) {
        return types.rename(access, typeId, body.name()).map(LedgerWebMapper::toResponse);
    }

    @DeleteMapping("/{typeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> delete(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID typeId) {
        return types.delete(access, typeId);
    }
}
