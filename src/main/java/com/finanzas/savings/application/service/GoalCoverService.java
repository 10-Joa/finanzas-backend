package com.finanzas.savings.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.savings.application.port.in.GoalCoverUseCase;
import com.finanzas.savings.application.port.out.CoverAssetRepository;
import com.finanzas.savings.application.port.out.GoalRepository;
import com.finanzas.savings.domain.CoverAsset;
import com.finanzas.savings.domain.SavingsGoal;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class GoalCoverService implements GoalCoverUseCase {

    private static final Logger log = LoggerFactory.getLogger(GoalCoverService.class);

    private final GoalRepository goals;
    private final CoverAssetRepository covers;
    private final TransactionRunner tx;
    private final ChangeLog changes;

    GoalCoverService(GoalRepository goals, CoverAssetRepository covers, TransactionRunner tx, ChangeLog changes) {
        this.goals = goals;
        this.covers = covers;
        this.tx = tx;
        this.changes = changes;
    }

    /** La foto se lee entera antes de abrir la transacción: una subida lenta no retiene la meta. */
    @Override
    public Mono<SavingsGoal> upload(WorkspaceAccess access, UUID goalId, Mono<byte[]> content) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId ws = access.workspaceId();
            return goals.findById(ws, goalId).switchIfEmpty(notFound())
                    .then(content.switchIfEmpty(Mono.error(() -> new ValidationException("file", "Falta la foto"))))
                    .map(CoverAsset::of)
                    .flatMap(cover -> tx.inTransaction(goals.findByIdForUpdate(ws, goalId).switchIfEmpty(notFound())
                            .flatMap(goal -> covers.replace(goal, cover).then(Mono.defer(() -> changes.record(ws, access.userId(), "goal",
                                    goalId, ChangeLog.UPDATE, Map.of("cover", Map.of("after", cover.mime()))))))
                            .then(Mono.defer(() -> goals.findById(ws, goalId)))));
        }).doOnSuccess(goal -> log.info("Foto de meta actualizada user={} workspace={} meta={}",
                access.userId().value(), access.workspaceId().value(), goalId));
    }

    @Override
    public Mono<Void> remove(WorkspaceAccess access, UUID goalId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return tx.inTransaction(goals.findByIdForUpdate(access.workspaceId(), goalId).switchIfEmpty(notFound())
                    .filter(goal -> goal.coverAssetId() != null)
                    .switchIfEmpty(Mono.error(() -> new NotFoundException("La foto")))
                    .flatMap(goal -> covers.remove(goal).then(Mono.defer(() -> changes.record(access.workspaceId(), access.userId(),
                            "goal", goalId, ChangeLog.UPDATE, Map.of("cover", Map.of("before", "photo")))))));
        }).doOnSuccess(done -> log.info("Foto de meta quitada user={} workspace={} meta={}",
                access.userId().value(), access.workspaceId().value(), goalId));
    }

    @Override
    public Mono<CoverAsset> download(WorkspaceAccess access, UUID goalId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return goals.findById(access.workspaceId(), goalId).switchIfEmpty(notFound())
                    .flatMap(goal -> covers.findCover(access.workspaceId(), goalId))
                    .switchIfEmpty(Mono.error(() -> new NotFoundException("La foto")));
        });
    }

    private static <T> Mono<T> notFound() {
        return Mono.error(() -> new NotFoundException("La meta"));
    }
}
