package com.finanzas.savings.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.savings.application.port.in.GoalForecastQuery;
import com.finanzas.savings.application.port.out.ContributionRepository;
import com.finanzas.savings.application.port.out.GoalRepository;
import com.finanzas.savings.domain.GoalForecast;
import com.finanzas.savings.domain.GoalProgress;
import com.finanzas.savings.domain.GoalProjection;
import com.finanzas.savings.domain.TermOptions;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class GoalForecastService implements GoalForecastQuery {

    private final GoalRepository goals;
    private final ContributionRepository contributions;
    private final WorkspaceSettingsProvider settings;
    private final Clock clock;

    GoalForecastService(GoalRepository goals, ContributionRepository contributions, WorkspaceSettingsProvider settings, Clock clock) {
        this.goals = goals;
        this.contributions = contributions;
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    public Mono<GoalProgress> progress(WorkspaceAccess access, UUID goalId) {
        return forecast(access, goalId).map(GoalForecast::progress);
    }

    @Override
    public Mono<GoalProjection> simulate(WorkspaceAccess access, UUID goalId, BigDecimal monthly) {
        return forecast(access, goalId).map(forecast -> forecast.simulate(monthly));
    }

    @Override
    public Mono<TermOptions> terms(WorkspaceAccess access, UUID goalId, BigDecimal years) {
        return forecast(access, goalId).map(forecast -> forecast.terms(years));
    }

    private Mono<GoalForecast> forecast(WorkspaceAccess access, UUID goalId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            WorkspaceId ws = access.workspaceId();
            return goals.findById(ws, goalId).switchIfEmpty(Mono.error(() -> new NotFoundException("La meta")))
                    .flatMap(goal -> today(ws).flatMap(today ->
                            contributions.sumSince(ws, goalId, GoalForecast.averageSince(today))
                                    .map(recent -> new GoalForecast(goal, recent, today))));
        });
    }

    private Mono<LocalDate> today(WorkspaceId workspaceId) {
        return settings.find(workspaceId)
                .switchIfEmpty(Mono.error(() -> new NotFoundException("El espacio")))
                .map(ws -> clock.instant().atZone(ws.timezone()).toLocalDate());
    }
}
