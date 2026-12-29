package com.finanzas.savings.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.ledger.api.AccountInfo;
import com.finanzas.ledger.api.LedgerFacade;
import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.savings.application.port.in.ContributionCommand;
import com.finanzas.savings.application.port.in.ContributionsUseCase;
import com.finanzas.savings.application.port.out.ContributionRepository;
import com.finanzas.savings.application.port.out.GoalRepository;
import com.finanzas.savings.domain.Contribution;
import com.finanzas.savings.domain.GoalTotal;
import com.finanzas.savings.domain.SavingsGoal;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.RequestLanguage;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.DateRange;
import com.finanzas.shared.domain.Language;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Un aporte es solo un apunte o, con las dos cuentas, además una transferencia de ledger; se guardan juntos o ninguno. */
@Service
class ContributionsService implements ContributionsUseCase {

    private static final Logger log = LoggerFactory.getLogger(ContributionsService.class);
    private static final int MAX_KEY_LENGTH = 100;

    private final GoalRepository goals;
    private final ContributionRepository contributions;
    private final LedgerFacade ledger;
    private final WorkspaceSettingsProvider settings;
    private final TransactionRunner tx;
    private final Clock clock;
    private final ChangeLog changes;

    ContributionsService(GoalRepository goals, ContributionRepository contributions, LedgerFacade ledger,
                         WorkspaceSettingsProvider settings, TransactionRunner tx, Clock clock, ChangeLog changes) {
        this.goals = goals;
        this.contributions = contributions;
        this.ledger = ledger;
        this.settings = settings;
        this.tx = tx;
        this.clock = clock;
        this.changes = changes;
    }

    @Override
    public Flux<Contribution> list(WorkspaceAccess access, UUID goalId) {
        return Flux.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return goals.findById(access.workspaceId(), goalId).switchIfEmpty(notFound())
                    .flatMapMany(goal -> contributions.findByGoal(access.workspaceId(), goalId));
        });
    }

    @Override
    public Flux<GoalTotal> totals(WorkspaceAccess access, String month) {
        return Flux.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            DateRange range = DateRange.ofMonth(parse(month));
            return contributions.totals(access.workspaceId(), range.from(), range.to());
        });
    }

    private static YearMonth parse(String month) {
        try {
            return YearMonth.parse(month == null ? "" : month);
        } catch (DateTimeParseException e) {
            throw new ValidationException("month", "Indica el mes como AAAA-MM, por ejemplo 2026-12");
        }
    }

    /**
     * La tabla no guarda la clave de idempotencia: el id del aporte sale de ella, así que un reintento encuentra el
     * original y dos peticiones iguales a la vez no pueden guardar dos.
     */
    @Override
    public Mono<Contribution> add(WorkspaceAccess access, UUID goalId, ContributionCommand command, String idempotencyKey) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId ws = access.workspaceId();
            String key = cleanKey(idempotencyKey);
            UUID id = key == null ? UUID.randomUUID()
                    : UUID.nameUUIDFromBytes((ws.value() + "|contribution|" + key).getBytes(StandardCharsets.UTF_8));
            Mono<Contribution> original = contributions.findAnyById(ws, id).flatMap(existing -> replay(existing, goalId, command));
            return today(access).flatMap(today -> tx.inTransaction(goals.findByIdForUpdate(ws, goalId)
                            .switchIfEmpty(notFound())
                            .flatMap(goal -> original.switchIfEmpty(Mono.defer(() -> create(access, goal, id, command, today))))))
                    .onErrorResume(DuplicateKeyException.class, error -> original.switchIfEmpty(Mono.error(error)));
        }).doOnSuccess(saved -> log.info("Aporte registrado user={} workspace={} meta={} aporte={} movimiento={}",
                access.userId().value(), access.workspaceId().value(), goalId, saved.id(), saved.transactionId()));
    }

    @Override
    public Mono<Void> delete(WorkspaceAccess access, UUID goalId, UUID contributionId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId ws = access.workspaceId();
            return tx.inTransaction(goals.findByIdForUpdate(ws, goalId)
                    .switchIfEmpty(notFound())
                    .flatMap(goal -> contributions.findByGoal(ws, goalId).filter(c -> c.id().equals(contributionId)).next()
                            .switchIfEmpty(Mono.error(() -> new NotFoundException("El aporte")))
                            .doOnNext(contribution -> contribution.requireDeletable(goal)))
                    .flatMap(contribution -> contributions.markContributionDeleted(ws, contributionId, clock.instant())
                            .then(Mono.defer(() -> changes.deleted(access, "contribution", contributionId, contribution)))));
        }).doOnSuccess(done -> log.info("Aporte borrado user={} workspace={} meta={} aporte={}",
                access.userId().value(), access.workspaceId().value(), goalId, contributionId));
    }

    private Mono<Contribution> create(WorkspaceAccess access, SavingsGoal goal, UUID id, ContributionCommand c, LocalDate today) {
        Contribution contribution = Contribution.create(id, goal, c.date() == null ? today : c.date(), c.amount(), c.note(),
                access.userId(), today);
        Mono<Contribution> ready = c.fromAccountId() == null && c.toAccountId() == null ? Mono.just(contribution)
                : transfer(access, goal, contribution, c).map(movement -> contribution.withTransaction(movement.id()));
        return ready.flatMap(saved -> contributions.save(access.workspaceId(), saved))
                .flatMap(saved -> changes.created(access, "contribution", saved.id(), saved).thenReturn(saved));
    }

    /** El dinero va de {@code fromAccountId} a {@code toAccountId}; en un retiro, la cuenta de ahorro es la de origen. */
    private Mono<RegisteredTransaction> transfer(WorkspaceAccess access, SavingsGoal goal, Contribution contribution,
                                                 ContributionCommand c) {
        requireDirection(goal, contribution, c);
        boolean withdrawal = contribution.isWithdrawal();
        return account(access, c.fromAccountId(), "fromAccountId").flatMap(from ->
                account(access, c.toAccountId(), "toAccountId").flatMap(to -> {
                    AccountInfo savings = withdrawal ? from : to;
                    AccountInfo other = withdrawal ? to : from;
                    Money amount = new Money(contribution.amount().abs(), goal.currency());
                    Mono<String> note = contribution.note() != null ? Mono.just(contribution.note())
                            : RequestLanguage.current().map(language -> automaticNote(goal, withdrawal, language));
                    return SavingsAccounts.check(savings, goal, withdrawal ? "fromAccountId" : "toAccountId")
                            .then(Mono.defer(() -> inCurrencyOf(access, other, amount, c.exchangeRate(), contribution.date())))
                            .flatMap(converted -> {
                                boolean same = converted.currency().equals(amount.currency());
                                Money leaving = withdrawal ? amount : converted;
                                Money entering = withdrawal ? converted : amount;
                                return note.flatMap(text -> ledger.registerTransfer(access, contribution.date(), leaving.amount(), from.id(),
                                        to.id(), same ? null : entering.amount(), text, null, null));
                            });
                }));
    }

    /** La nota de la transferencia cuando el aporte no lleva ninguna. */
    static String automaticNote(SavingsGoal goal, boolean withdrawal, Language language) {
        return goal.name() + " · " + (withdrawal ? language.pick("retiro", "withdrawal") : language.pick("aporte", "contribution"));
    }

    private static void requireDirection(SavingsGoal goal, Contribution contribution, ContributionCommand c) {
        if (c.fromAccountId() == null || c.toAccountId() == null) {
            throw new ValidationException(c.fromAccountId() == null ? "fromAccountId" : "toAccountId",
                    "Indica las dos cuentas, o ninguna si solo quieres apuntarlo");
        }
        if (c.fromAccountId().equals(c.toAccountId())) {
            throw new BusinessRuleException("TRANSFER_SAME_ACCOUNT", "El origen y el destino no pueden ser la misma cuenta");
        }
        if (contribution.isWithdrawal() && c.toAccountId().equals(goal.linkedAccountId())) {
            throw new ValidationException("toAccountId", "En un retiro el dinero sale de la cuenta de ahorro: va en fromAccountId");
        }
        if (!contribution.isWithdrawal() && c.fromAccountId().equals(goal.linkedAccountId())) {
            throw new ValidationException("fromAccountId", "En un aporte el dinero entra en la cuenta de ahorro: va en toAccountId");
        }
    }

    private Mono<Money> inCurrencyOf(WorkspaceAccess access, AccountInfo other, Money amount, BigDecimal given, LocalDate date) {
        if (other.currency().equals(amount.currency())) {
            return Mono.just(amount);
        }
        if (given != null && given.signum() <= 0) {
            return Mono.error(new ValidationException("exchangeRate", "El tipo de cambio debe ser mayor que cero"));
        }
        return (given != null ? Mono.just(given) : ledger.findExchangeRate(access, amount.currency(), other.currency(), date))
                .switchIfEmpty(Mono.error(() -> new BusinessRuleException("EXCHANGE_RATE_REQUIRED",
                        "Las cuentas tienen monedas distintas: indica el tipo de cambio")))
                .map(rate -> amount.convertTo(other.currency(), rate));
    }

    private Mono<AccountInfo> account(WorkspaceAccess access, UUID id, String field) {
        return ledger.findAccount(access, id)
                .filter(account -> !account.archived())
                .switchIfEmpty(Mono.error(() -> new ValidationException(field,
                        "La cuenta no existe en este espacio o está archivada")));
    }

    private static Mono<Contribution> replay(Contribution existing, UUID goalId, ContributionCommand c) {
        return existing.sameRequest(goalId, c.amount(), c.date(), c.note(), c.fromAccountId() != null || c.toAccountId() != null)
                ? Mono.just(existing)
                : Mono.error(new ConflictException("IDEMPOTENCY_KEY_REUSED",
                "Esa Idempotency-Key ya se usó con otro cuerpo; usa una clave nueva para un aporte distinto"));
    }

    private Mono<LocalDate> today(WorkspaceAccess access) {
        return settings.find(access.workspaceId())
                .switchIfEmpty(Mono.error(() -> new NotFoundException("El espacio")))
                .map(ws -> clock.instant().atZone(ws.timezone()).toLocalDate());
    }

    private static String cleanKey(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        String key = header.strip();
        if (key.length() > MAX_KEY_LENGTH) {
            throw new ValidationException("Idempotency-Key", "La clave admite hasta " + MAX_KEY_LENGTH + " caracteres");
        }
        return key;
    }

    private static <T> Mono<T> notFound() {
        return Mono.error(() -> new NotFoundException("La meta"));
    }
}
