package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.application.port.in.CardMonthsQuery;
import com.finanzas.ledger.application.port.out.AccountRepository;
import com.finanzas.ledger.application.port.out.CardActivityPort;
import com.finanzas.ledger.application.port.out.CardStatementRepository;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.domain.CardCycles;
import com.finanzas.ledger.domain.CardMonth;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class CardMonthsService implements CardMonthsQuery {

    /** Un año y el periodo abierto. */
    static final int MONTHS = 13;

    private final CardFinder cards;
    private final AccountRepository accounts;
    private final CardStatementRepository statements;
    private final CardActivityPort activity;
    private final LedgerContext context;

    CardMonthsService(CardFinder cards, AccountRepository accounts, CardStatementRepository statements, CardActivityPort activity,
                      LedgerContext context) {
        this.cards = cards;
        this.accounts = accounts;
        this.statements = statements;
        this.activity = activity;
        this.context = context;
    }

    @Override
    public Flux<CardMonth> months(WorkspaceAccess access, UUID cardId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            WorkspaceId ws = access.workspaceId();
            return cards.require(ws, cardId).flatMap(card -> Mono.zip(context.forWorkspace(ws),
                            accounts.findExtraOf(ws, cardId).map(Account::id).map(Optional::of).defaultIfEmpty(Optional.empty()),
                            statements.findByAccount(ws, cardId).collectList())
                    .flatMap(all -> months(card, all.getT2().orElse(null), new CardCycles(card, all.getT3()), all.getT1().today())));
        }).flatMapMany(Flux::fromIterable);
    }

    private Mono<List<CardMonth>> months(Account card, UUID extraId, CardCycles cycles, LocalDate today) {
        LocalDate from = cycles.closing(cycles.periodOf(today).minusMonths(MONTHS)).plusDays(1);
        return activity.findDays(card, extraId, from).collectList().map(days -> CardMonth.of(cycles, days, today, MONTHS));
    }
}
