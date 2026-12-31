package com.finanzas.recurring.adapter.in.web;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.recurring.adapter.in.web.dto.RecurringRuleRequest;
import com.finanzas.recurring.adapter.in.web.dto.RecurringRuleResponse;
import com.finanzas.recurring.adapter.in.web.dto.RegisterOccurrenceRequest;
import com.finanzas.recurring.application.port.in.ListRecurringRulesQuery;
import com.finanzas.recurring.application.port.in.ManageRecurringRulesUseCase;
import com.finanzas.recurring.application.port.in.RecurringRuleCommand;
import com.finanzas.recurring.application.port.in.RegisterOccurrenceCommand;
import com.finanzas.recurring.application.port.in.RegisterOccurrenceUseCase;
import com.finanzas.recurring.domain.RecurringRule;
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

/** Adaptador de entrada HTTP de reglas recurrentes. El espacio sale de {@code @CurrentWorkspace}; el rol lo exige cada caso de uso. */
@RestController
@RequestMapping("/api/v1/recurring-rules")
class RecurringRuleController {

    private final ManageRecurringRulesUseCase manage;
    private final RegisterOccurrenceUseCase register;
    private final ListRecurringRulesQuery query;

    RecurringRuleController(ManageRecurringRulesUseCase manage, RegisterOccurrenceUseCase register, ListRecurringRulesQuery query) {
        this.manage = manage;
        this.register = register;
        this.query = query;
    }

    @GetMapping
    Flux<RecurringRuleResponse> list(@CurrentWorkspace WorkspaceAccess access) {
        return query.list(access).map(RecurringRuleController::toResponse);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Mono<RecurringRuleResponse> create(@CurrentWorkspace WorkspaceAccess access, @Valid @RequestBody RecurringRuleRequest body) {
        return manage.create(access, toCommand(body)).map(RecurringRuleController::toResponse);
    }

    @PutMapping("/{ruleId}")
    Mono<RecurringRuleResponse> update(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID ruleId,
                                       @Valid @RequestBody RecurringRuleRequest body) {
        return manage.update(access, ruleId, toCommand(body)).map(RecurringRuleController::toResponse);
    }

    @DeleteMapping("/{ruleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> delete(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID ruleId) {
        return manage.delete(access, ruleId);
    }

    @PostMapping("/{ruleId}/register")
    Mono<RecurringRuleResponse> register(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID ruleId,
                                         @Valid @RequestBody RegisterOccurrenceRequest b) {
        return register.register(access, ruleId, new RegisterOccurrenceCommand(b.dueDate(), b.date(), b.amount(), b.accountId(),
                b.exchangeRate())).map(RecurringRuleController::toResponse);
    }

    private static RecurringRuleCommand toCommand(RecurringRuleRequest b) {
        return new RecurringRuleCommand(b.name(), b.type(), b.amount(), b.accountId(), b.categoryId(), b.dayOfMonth(),
                b.dayOfWeek(), b.startDate(), b.endDate(), b.isEstimated(), b.active());
    }

    private static RecurringRuleResponse toResponse(RecurringRule r) {
        return new RecurringRuleResponse(r.id(), r.name(), r.type().name(), r.amount(), r.estimated(), r.accountId(),
                r.categoryId(), r.dayOfMonth(), r.dayOfWeek(), r.startDate(), r.endDate(), r.active(), r.nextRun());
    }
}
