package com.finanzas.installments.support;

import com.finanzas.installments.application.port.out.InstallmentPlanRepository;
import com.finanzas.installments.domain.Installment;
import com.finanzas.installments.domain.InstallmentPlan;
import com.finanzas.installments.domain.InstallmentStatus;
import com.finanzas.installments.domain.PlanStatus;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public class InMemoryInstallmentPlanRepository implements InstallmentPlanRepository {

    private final Map<UUID, InstallmentPlan> plans = new LinkedHashMap<>();

    @Override
    public Mono<InstallmentPlan> save(InstallmentPlan plan) {
        plans.put(plan.id(), plan);
        return Mono.just(plan);
    }

    @Override
    public Mono<InstallmentPlan> findById(WorkspaceId workspaceId, UUID id) {
        return Mono.justOrEmpty(plans.get(id)).filter(p -> p.workspaceId().equals(workspaceId));
    }

    @Override
    public Mono<InstallmentPlan> findByIdForUpdate(WorkspaceId workspaceId, UUID id) {
        return findById(workspaceId, id);
    }

    @Override
    public Flux<InstallmentPlan> findAll(WorkspaceId workspaceId) {
        return Flux.fromIterable(plans.values()).filter(p -> p.workspaceId().equals(workspaceId));
    }

    @Override
    public Mono<Void> savePayment(InstallmentPlan plan, int number) {
        return save(plan).then();
    }

    @Override
    public Mono<Boolean> reopenPaidWith(WorkspaceId workspaceId, UUID transactionId) {
        for (InstallmentPlan p : plans.values()) {
            if (p.workspaceId().equals(workspaceId) && p.installments().stream().anyMatch(i -> transactionId.equals(i.paymentTransactionId()))) {
                plans.put(p.id(), new InstallmentPlan(p.id(), p.workspaceId(), p.cardAccountId(), p.description(),
                        p.purchaseTransactionId(), p.principal(), p.interestType(), p.annualRate(), p.firstDueDate(),
                        p.installments().stream().map(i -> transactionId.equals(i.paymentTransactionId())
                                ? new Installment(i.number(), i.dueDate(), i.estimated(), i.principal(), null, InstallmentStatus.PENDING, null)
                                : i).toList()));
                return Mono.just(true);
            }
        }
        return Mono.just(false);
    }

    @Override
    public Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at) {
        plans.remove(id);
        return Mono.empty();
    }

    @Override
    public Mono<Boolean> existsActiveWithPurchase(WorkspaceId workspaceId, UUID transactionId) {
        return findAll(workspaceId).any(p -> transactionId.equals(p.purchaseTransactionId()) && p.status() == PlanStatus.ACTIVE);
    }

    @Override
    public Mono<Boolean> existsActiveWithCard(WorkspaceId workspaceId, UUID accountId) {
        return findAll(workspaceId).any(p -> p.cardAccountId().equals(accountId) && p.status() == PlanStatus.ACTIVE);
    }
}
