package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.application.port.in.ManageAccountTypesUseCase;
import com.finanzas.ledger.application.port.out.AccountTypeRepository;
import com.finanzas.ledger.domain.CustomAccountType;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class ManageAccountTypesService implements ManageAccountTypesUseCase {

    private static final Logger log = LoggerFactory.getLogger(ManageAccountTypesService.class);
    private static final String ENTITY = "account_type";

    private final AccountTypeRepository types;
    private final TransactionRunner tx;
    private final Clock clock;
    private final ChangeLog changes;

    ManageAccountTypesService(AccountTypeRepository types, TransactionRunner tx, Clock clock, ChangeLog changes) {
        this.types = types;
        this.tx = tx;
        this.clock = clock;
        this.changes = changes;
    }

    @Override
    public Flux<CustomAccountType> list(WorkspaceAccess access) {
        return Flux.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return types.findAll(access.workspaceId());
        });
    }

    @Override
    public Mono<CustomAccountType> create(WorkspaceAccess access, String name) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            CustomAccountType type = CustomAccountType.create(access.workspaceId(), name);
            return tx.inTransaction(requireFreeName(type).then(Mono.defer(() -> types.save(type)))
                            .flatMap(saved -> changes.created(access, ENTITY, saved.id(), saved).thenReturn(saved)))
                    .onErrorMap(DuplicateKeyException.class, e -> nameTaken())
                    .doOnSuccess(saved -> log.info("Tipo de cuenta creado user={} workspace={} tipo={}",
                            access.userId().value(), access.workspaceId().value(), type.id()));
        });
    }

    @Override
    public Mono<CustomAccountType> rename(WorkspaceAccess access, UUID typeId, String name) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return tx.inTransaction(find(access.workspaceId(), typeId).flatMap(current -> {
                        CustomAccountType renamed = current.rename(name);
                        return requireFreeName(renamed).then(Mono.defer(() -> types.update(renamed)))
                                .flatMap(saved -> changes.updated(access, ENTITY, typeId, current, saved).thenReturn(saved));
                    }))
                    .onErrorMap(DuplicateKeyException.class, e -> nameTaken())
                    .doOnSuccess(saved -> log.info("Tipo de cuenta actualizado user={} workspace={} tipo={}",
                            access.userId().value(), access.workspaceId().value(), typeId));
        });
    }

    @Override
    public Mono<Void> delete(WorkspaceAccess access, UUID typeId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId ws = access.workspaceId();
            return tx.inTransaction(find(ws, typeId).flatMap(type -> types.isInUse(ws, typeId).flatMap(used -> used
                            ? Mono.<Void>error(new ConflictException("ACCOUNT_TYPE_IN_USE",
                            "Hay cuentas de este tipo, quizá archivadas. Cámbiales el tipo o bórralas primero"))
                            : types.markDeleted(ws, typeId, clock.instant())
                                    .then(Mono.defer(() -> changes.deleted(access, ENTITY, typeId, type))))))
                    .doOnSuccess(done -> log.info("Tipo de cuenta borrado user={} workspace={} tipo={}",
                            access.userId().value(), ws.value(), typeId));
        });
    }

    private Mono<CustomAccountType> find(WorkspaceId workspaceId, UUID typeId) {
        return types.findByIdForUpdate(workspaceId, typeId)
                .switchIfEmpty(Mono.error(() -> new NotFoundException("El tipo de cuenta")));
    }

    private Mono<Void> requireFreeName(CustomAccountType type) {
        Mono<Boolean> taken = type.isNamedLikeABuiltIn() ? Mono.just(true) : types.existsLike(type);
        return taken.flatMap(yes -> yes ? Mono.<Void>error(nameTaken()) : Mono.<Void>empty());
    }

    private static BusinessRuleException nameTaken() {
        return new BusinessRuleException("ACCOUNT_TYPE_NAME_TAKEN", "Ya existe un tipo de cuenta con ese nombre");
    }
}
