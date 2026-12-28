package com.finanzas.installments.adapter.in.web;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.installments.adapter.in.web.dto.InstallmentPlanRequest;
import com.finanzas.installments.adapter.in.web.dto.InstallmentPlanResponse;
import com.finanzas.installments.adapter.in.web.dto.InstallmentResponse;
import com.finanzas.installments.adapter.in.web.dto.MarkInstallmentRequest;
import com.finanzas.installments.adapter.in.web.dto.PayInstallmentRequest;
import com.finanzas.installments.application.port.in.CreatePlanCommand;
import com.finanzas.installments.application.port.in.InstallmentPlansQuery;
import com.finanzas.installments.application.port.in.ManageInstallmentPlansUseCase;
import com.finanzas.installments.application.port.in.MarkInstallmentCommand;
import com.finanzas.installments.application.port.in.MarkInstallmentUseCase;
import com.finanzas.installments.application.port.in.PayInstallmentCommand;
import com.finanzas.installments.application.port.in.PayInstallmentUseCase;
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

/** Adaptador de entrada HTTP de compras en cuotas. El espacio sale de {@code @CurrentWorkspace}; el rol lo exige cada caso de uso. */
@RestController
@RequestMapping("/api/v1/installment-plans")
class InstallmentPlanController {

    private final ManageInstallmentPlansUseCase manage;
    private final InstallmentPlansQuery query;
    private final PayInstallmentUseCase pay;
    private final MarkInstallmentUseCase mark;

    InstallmentPlanController(ManageInstallmentPlansUseCase manage, InstallmentPlansQuery query, PayInstallmentUseCase pay,
                              MarkInstallmentUseCase mark) {
        this.manage = manage;
        this.query = query;
        this.pay = pay;
        this.mark = mark;
    }

    @GetMapping
    Flux<InstallmentPlanResponse> list(@CurrentWorkspace WorkspaceAccess access) {
        return query.list(access).map(InstallmentPlanResponse::of);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Mono<InstallmentPlanResponse> create(@CurrentWorkspace WorkspaceAccess access, @Valid @RequestBody InstallmentPlanRequest b) {
        return manage.create(access, new CreatePlanCommand(b.cardAccountId(), b.description(), b.principalAmount(),
                b.installmentsCount(), b.interestType(), b.annualRate(), b.firstDueDate(),
                Boolean.TRUE.equals(b.registerPurchase()), b.categoryId(), b.purchaseDate(),
                b.estimatedInstallment(), b.exchangeRate())).map(InstallmentPlanResponse::of);
    }

    @GetMapping("/{planId}")
    Mono<InstallmentPlanResponse> get(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID planId) {
        return query.get(access, planId).map(InstallmentPlanResponse::of);
    }

    @DeleteMapping("/{planId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> delete(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID planId) {
        return manage.delete(access, planId);
    }

    @PostMapping("/{planId}/installments/{number}/pay")
    Mono<InstallmentResponse> pay(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID planId, @PathVariable int number,
                                  @Valid @RequestBody PayInstallmentRequest b) {
        return pay.pay(access, planId, number, new PayInstallmentCommand(b.fromAccountId(), b.actualAmount(), b.date(), b.note(),
                b.exchangeRate())).map(InstallmentResponse::of);
    }

    @PutMapping("/{planId}/installments/{number}/paid")
    Mono<InstallmentResponse> mark(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID planId, @PathVariable int number,
                                   @Valid @RequestBody MarkInstallmentRequest b) {
        return mark.mark(access, planId, number, new MarkInstallmentCommand(b.paid(), b.actualAmount(), b.paymentTransactionId()))
                .map(InstallmentResponse::of);
    }
}
