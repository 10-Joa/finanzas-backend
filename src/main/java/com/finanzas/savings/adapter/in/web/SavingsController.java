package com.finanzas.savings.adapter.in.web;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.savings.adapter.in.web.dto.ContributionRequest;
import com.finanzas.savings.adapter.in.web.dto.ContributionResponse;
import com.finanzas.savings.adapter.in.web.dto.GoalItemRequest;
import com.finanzas.savings.adapter.in.web.dto.GoalItemResponse;
import com.finanzas.savings.adapter.in.web.dto.GoalPlaceRequest;
import com.finanzas.savings.adapter.in.web.dto.GoalPlaceResponse;
import com.finanzas.savings.adapter.in.web.dto.GoalProfileRequest;
import com.finanzas.savings.adapter.in.web.dto.GoalRequest;
import com.finanzas.savings.adapter.in.web.dto.GoalResponse;
import com.finanzas.savings.adapter.in.web.dto.GoalTotalResponse;
import com.finanzas.savings.adapter.in.web.dto.SavingsSummaryResponse;
import com.finanzas.savings.application.port.in.ContributionCommand;
import com.finanzas.savings.application.port.in.ContributionsUseCase;
import com.finanzas.savings.application.port.in.GoalCommand;
import com.finanzas.savings.application.port.in.GoalItemCommand;
import com.finanzas.savings.application.port.in.GoalsQuery;
import com.finanzas.savings.application.port.in.ManageGoalDetailsUseCase;
import com.finanzas.savings.application.port.in.ManageGoalsUseCase;
import com.finanzas.savings.application.port.in.PlaceCommand;
import com.finanzas.savings.domain.GoalProfile;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de entrada HTTP de metas de ahorro. El espacio sale de {@code @CurrentWorkspace}; el rol lo exige cada caso de uso. */
@RestController
@RequestMapping("/api/v1/savings")
class SavingsController {

    private final ManageGoalsUseCase manage;
    private final GoalsQuery query;
    private final ManageGoalDetailsUseCase details;
    private final ContributionsUseCase contributions;

    SavingsController(ManageGoalsUseCase manage, GoalsQuery query, ManageGoalDetailsUseCase details,
                      ContributionsUseCase contributions) {
        this.manage = manage;
        this.query = query;
        this.details = details;
        this.contributions = contributions;
    }

    @GetMapping("/summary")
    Mono<SavingsSummaryResponse> summary(@CurrentWorkspace WorkspaceAccess access) {
        return query.overview(access).map(SavingsSummaryResponse::of);
    }

    @GetMapping("/goals")
    Flux<GoalResponse> list(@CurrentWorkspace WorkspaceAccess access, @RequestParam(required = false) String status) {
        return query.list(access, status).map(GoalResponse::of);
    }

    @PostMapping("/goals")
    @ResponseStatus(HttpStatus.CREATED)
    Mono<GoalResponse> create(@CurrentWorkspace WorkspaceAccess access, @Valid @RequestBody GoalRequest body) {
        return manage.create(access, toCommand(body)).map(GoalResponse::of);
    }

    @GetMapping("/goals/{goalId}")
    Mono<GoalResponse> get(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId) {
        return query.get(access, goalId).map(GoalResponse::of);
    }

    @PutMapping("/goals/{goalId}")
    Mono<GoalResponse> update(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId,
                              @Valid @RequestBody GoalRequest body) {
        return manage.update(access, goalId, toCommand(body)).map(GoalResponse::of);
    }

    @DeleteMapping("/goals/{goalId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> delete(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId) {
        return manage.delete(access, goalId);
    }

    @PutMapping("/goals/{goalId}/profile")
    Mono<GoalResponse> updateProfile(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId,
                                     @Valid @RequestBody GoalProfileRequest b) {
        return manage.updateProfile(access, goalId, new GoalProfile(b.destination(), b.durationLabel(), b.motivationQuote(), b.notes()))
                .map(GoalResponse::of);
    }

    @GetMapping("/goals/{goalId}/places")
    Flux<GoalPlaceResponse> places(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId) {
        return details.places(access, goalId).map(GoalPlaceResponse::of);
    }

    @PostMapping("/goals/{goalId}/places")
    @ResponseStatus(HttpStatus.CREATED)
    Mono<GoalPlaceResponse> createPlace(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId,
                                        @Valid @RequestBody GoalPlaceRequest body) {
        return details.createPlace(access, goalId, toCommand(body)).map(GoalPlaceResponse::of);
    }

    @PutMapping("/goals/{goalId}/places/{placeId}")
    Mono<GoalPlaceResponse> updatePlace(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId,
                                        @PathVariable UUID placeId, @Valid @RequestBody GoalPlaceRequest body) {
        return details.updatePlace(access, goalId, placeId, toCommand(body)).map(GoalPlaceResponse::of);
    }

    @DeleteMapping("/goals/{goalId}/places/{placeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> deletePlace(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId, @PathVariable UUID placeId) {
        return details.deletePlace(access, goalId, placeId);
    }

    @GetMapping("/goals/{goalId}/items")
    Flux<GoalItemResponse> items(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId) {
        return details.items(access, goalId).map(GoalItemResponse::of);
    }

    @PostMapping("/goals/{goalId}/items")
    @ResponseStatus(HttpStatus.CREATED)
    Mono<GoalItemResponse> createItem(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId,
                                      @Valid @RequestBody GoalItemRequest b) {
        return details.createItem(access, goalId, new GoalItemCommand(b.name(), b.amount(), b.sortOrder())).map(GoalItemResponse::of);
    }

    @PutMapping("/goals/{goalId}/items/{itemId}")
    Mono<GoalItemResponse> updateItem(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId,
                                      @PathVariable UUID itemId, @Valid @RequestBody GoalItemRequest b) {
        return details.updateItem(access, goalId, itemId, new GoalItemCommand(b.name(), b.amount(), b.sortOrder()))
                .map(GoalItemResponse::of);
    }

    @DeleteMapping("/goals/{goalId}/items/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> deleteItem(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId, @PathVariable UUID itemId) {
        return details.deleteItem(access, goalId, itemId);
    }

    @GetMapping("/contributions/totals")
    Flux<GoalTotalResponse> totals(@CurrentWorkspace WorkspaceAccess access, @RequestParam(required = false) String month) {
        return contributions.totals(access, month).map(GoalTotalResponse::of);
    }

    @GetMapping("/goals/{goalId}/contributions")
    Flux<ContributionResponse> contributions(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId) {
        return contributions.list(access, goalId).map(ContributionResponse::of);
    }

    /** {@code Idempotency-Key} (opcional): un reintento con la misma clave y el mismo cuerpo devuelve el original. */
    @PostMapping("/goals/{goalId}/contributions")
    @ResponseStatus(HttpStatus.CREATED)
    Mono<ContributionResponse> contribute(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId,
                                          @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
                                          @Valid @RequestBody ContributionRequest b) {
        return contributions.add(access, goalId, new ContributionCommand(b.amount(), b.date(), b.note(), b.fromAccountId(),
                b.toAccountId(), b.exchangeRate()), idempotencyKey).map(ContributionResponse::of);
    }

    @DeleteMapping("/goals/{goalId}/contributions/{contributionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> deleteContribution(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId,
                                  @PathVariable UUID contributionId) {
        return contributions.delete(access, goalId, contributionId);
    }

    private static GoalCommand toCommand(GoalRequest b) {
        return new GoalCommand(b.name(), b.status(), b.targetAmount(), b.currency(), b.targetDate(), b.datePrecision(),
                b.plannedMonthly(), b.expectedReturnRate(), b.linkedAccountId(), b.priority());
    }

    private static PlaceCommand toCommand(GoalPlaceRequest b) {
        return new PlaceCommand(b.name(), b.note(), b.estimatedCost(), b.visited(), b.sortOrder());
    }
}
