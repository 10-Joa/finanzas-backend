package com.finanzas.savings.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettings;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.ledger.api.LedgerFacade;
import com.finanzas.savings.application.port.in.GoalCommand;
import com.finanzas.savings.application.port.in.GoalsQuery;
import com.finanzas.savings.application.port.in.ManageGoalsUseCase;
import com.finanzas.savings.application.port.in.SavingsOverview;
import com.finanzas.savings.application.port.out.ContributionRepository;
import com.finanzas.savings.application.port.out.CoverAssetRepository;
import com.finanzas.savings.application.port.out.GoalRepository;
import com.finanzas.savings.domain.DatePrecision;
import com.finanzas.savings.domain.GoalDraft;
import com.finanzas.savings.domain.GoalProfile;
import com.finanzas.savings.domain.GoalStatus;
import com.finanzas.savings.domain.SavingsGoal;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.ChangeSet;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class GoalsService implements ManageGoalsUseCase, GoalsQuery {

    private static final Logger log = LoggerFactory.getLogger(GoalsService.class);

    private final GoalRepository goals;
    private final ContributionRepository contributions;
    private final CoverAssetRepository covers;
    private final LedgerFacade ledger;
    private final WorkspaceSettingsProvider settings;
    private final TransactionRunner tx;
    private final Clock clock;
    private final ChangeLog changes;

    GoalsService(GoalRepository goals, ContributionRepository contributions, CoverAssetRepository covers, LedgerFacade ledger,
                 WorkspaceSettingsProvider settings, TransactionRunner tx, Clock clock, ChangeLog changes) {
        this.goals = goals;
        this.contributions = contributions;
        this.covers = covers;
        this.ledger = ledger;
        this.settings = settings;
        this.tx = tx;
        this.clock = clock;
        this.changes = changes;
    }

    @Override
    public Flux<SavingsGoal> list(WorkspaceAccess access, String status) {
        return Flux.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return goals.findAll(access.workspaceId(), GoalStatus.parseOptional(status));
        });
    }

    @Override
    public Mono<SavingsGoal> get(WorkspaceAccess access, UUID goalId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return goals.findById(access.workspaceId(), goalId).switchIfEmpty(notFound());
        });
    }

    @Override
    public Mono<SavingsOverview> overview(WorkspaceAccess access) {
        return list(access, null).collectList().flatMap(all -> settings(access).flatMap(ws -> {
            Map<Currency, BigDecimal> byCurrency = all.stream().collect(Collectors.groupingBy(SavingsGoal::currency,
                    Collectors.reducing(BigDecimal.ZERO, SavingsGoal::saved, BigDecimal::add)));
            LocalDate today = clock.instant().atZone(ws.timezone()).toLocalDate();
            Currency base = ws.baseCurrency();
            List<Currency> withoutRate = new ArrayList<>();
            return Flux.fromIterable(byCurrency.entrySet())
                    .filter(e -> e.getValue().signum() != 0)
                    .concatMap(e -> (e.getKey().equals(base) ? Mono.just(BigDecimal.ONE)
                            : ledger.findExchangeRate(access, e.getKey(), base, today))
                            .map(rate -> new Money(e.getValue(), e.getKey()).convertTo(base, rate))
                            .switchIfEmpty(Mono.fromRunnable(() -> withoutRate.add(e.getKey()))))
                    .reduce(Money.zero(base), Money::plus)
                    .map(total -> new SavingsOverview(total.amount(), List.copyOf(withoutRate), all));
        }));
    }

    @Override
    public Mono<SavingsGoal> create(WorkspaceAccess access, GoalCommand command) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            GoalDraft draft = draft(command);
            return settings(access).flatMap(ws -> {
                SavingsGoal goal = SavingsGoal.create(access.workspaceId(), draft, ws.baseCurrency(), clock.instant());
                return tx.inTransaction(checkAccount(access, goal, null).then(Mono.defer(() -> goals.save(goal)))
                        .flatMap(saved -> changes.created(access, "goal", saved.id(), saved).thenReturn(saved)));
            });
        }).doOnSuccess(goal -> log(access, "creada", goal.id()));
    }

    @Override
    public Mono<SavingsGoal> update(WorkspaceAccess access, UUID goalId, GoalCommand command) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            GoalDraft draft = draft(command);
            return tx.inTransaction(goals.findByIdForUpdate(access.workspaceId(), goalId)
                    .switchIfEmpty(notFound())
                    .flatMap(current -> {
                        SavingsGoal revised = current.revise(draft, clock.instant());
                        return checkCurrency(access, current, revised)
                                .then(Mono.defer(() -> checkAccount(access, revised, current.linkedAccountId())))
                                .then(Mono.defer(() -> goals.update(revised)))
                                .flatMap(saved -> changes.updated(access, "goal", goalId, current, saved).thenReturn(saved));
                    }));
        }).doOnSuccess(goal -> log(access, "actualizada", goalId));
    }

    @Override
    public Mono<SavingsGoal> updateProfile(WorkspaceAccess access, UUID goalId, GoalProfile profile) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return tx.inTransaction(goals.findByIdForUpdate(access.workspaceId(), goalId)
                    .switchIfEmpty(notFound())
                    .flatMap(current -> goals.update(current.withProfile(GoalProfile.of(profile.destination(),
                            profile.durationLabel(), profile.motivationQuote(), profile.notes())))
                            .flatMap(saved -> changes.record(access.workspaceId(), access.userId(), "goal", goalId, ChangeLog.UPDATE,
                                    ChangeSet.between(current.profile(), saved.profile())).thenReturn(saved))));
        });
    }

    @Override
    public Mono<Void> delete(WorkspaceAccess access, UUID goalId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId ws = access.workspaceId();
            return tx.inTransaction(goals.findByIdForUpdate(ws, goalId)
                    .switchIfEmpty(notFound())
                    .flatMap(goal -> contributions.markDeletedByGoal(ws, goalId, clock.instant())
                            // Una meta borrada no vuelve: su foto solo ocuparía sitio
                            .then(Mono.defer(() -> goal.coverAssetId() == null ? Mono.empty() : covers.remove(goal)))
                            .then(Mono.defer(() -> goals.markDeleted(ws, goalId, clock.instant())))
                            .then(Mono.defer(() -> changes.deleted(access, "goal", goalId, goal)))));
        }).doOnSuccess(done -> log(access, "borrada", goalId));
    }

    private Mono<Void> checkCurrency(WorkspaceAccess access, SavingsGoal current, SavingsGoal revised) {
        if (current.currency().equals(revised.currency())) {
            return Mono.empty();
        }
        return contributions.findByGoal(access.workspaceId(), current.id()).hasElements()
                .flatMap(used -> used ? Mono.error(new ValidationException("currency",
                        "No se puede cambiar la moneda de una meta con aportes")) : Mono.empty());
    }

    /** @param kept la que ya tenía: se acepta aunque esté archivada */
    private Mono<Void> checkAccount(WorkspaceAccess access, SavingsGoal goal, UUID kept) {
        UUID accountId = goal.linkedAccountId();
        if (accountId == null) {
            return Mono.empty();
        }
        return ledger.findAccount(access, accountId)
                .filter(account -> !account.archived() || accountId.equals(kept))
                .switchIfEmpty(Mono.error(() -> new ValidationException("linkedAccountId",
                        "La cuenta no existe en este espacio o está archivada")))
                .flatMap(account -> SavingsAccounts.check(account, goal, "linkedAccountId"));
    }

    private Mono<WorkspaceSettings> settings(WorkspaceAccess access) {
        return settings.find(access.workspaceId()).switchIfEmpty(Mono.error(() -> new NotFoundException("El espacio")));
    }

    private static GoalDraft draft(GoalCommand c) {
        return new GoalDraft(c.name(), GoalStatus.parseOptional(c.status()), c.targetAmount(), currency(c.currency()),
                c.targetDate(), DatePrecision.parseOptional(c.datePrecision()), c.plannedMonthly(), c.expectedReturnRate(),
                c.linkedAccountId(), c.priority());
    }

    private static Currency currency(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        try {
            Currency currency = Currency.getInstance(code.strip().toUpperCase(Locale.ROOT));
            if (currency.getDefaultFractionDigits() >= 0) {
                return currency;
            }
        } catch (IllegalArgumentException unknown) {
            // cae al error de abajo
        }
        throw new ValidationException("currency", "La moneda no es válida (use un código ISO 4217 como PEN o USD)");
    }

    private static <T> Mono<T> notFound() {
        return Mono.error(() -> new NotFoundException("La meta"));
    }

    private static void log(WorkspaceAccess access, String action, UUID goalId) {
        log.info("Meta {} user={} workspace={} meta={}", action, access.userId().value(), access.workspaceId().value(), goalId);
    }
}
