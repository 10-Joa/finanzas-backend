package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.application.port.in.ManageStatementsUseCase;
import com.finanzas.ledger.application.port.in.StatementCommand;
import com.finanzas.ledger.application.port.out.AccountRepository;
import com.finanzas.ledger.application.port.out.CardStatementRepository;
import com.finanzas.ledger.domain.CardStatement;
import com.finanzas.ledger.domain.StatementPeriod;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.domain.ChangeSet;
import com.finanzas.shared.domain.ValidationException;
import java.time.Instant;
import java.util.Optional;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class ManageStatementsService implements ManageStatementsUseCase {

    private static final Logger log = LoggerFactory.getLogger(ManageStatementsService.class);

    private final AccountRepository accounts;
    private final CardFinder cards;
    private final CardStatementRepository statements;
    private final ChangeLog changes;

    ManageStatementsService(AccountRepository accounts, CardFinder cards, CardStatementRepository statements, ChangeLog changes) {
        this.accounts = accounts;
        this.cards = cards;
        this.statements = statements;
        this.changes = changes;
    }

    @Override
    public Flux<CardStatement> list(WorkspaceAccess access, UUID accountId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return cards.require(access.workspaceId(), accountId);
        }).flatMapMany(card -> statements.findByAccount(access.workspaceId(), accountId));
    }

    @Override
    public Mono<CardStatement> upsert(WorkspaceAccess access, UUID accountId, String period, StatementCommand command) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            StatementPeriod parsed = StatementPeriod.parse(period);
            return cards.require(access.workspaceId(), accountId).flatMap(card -> requireExtra(access, accountId, command).then(Mono.defer(() ->
                    statements.find(access.workspaceId(), accountId, parsed)
                            .map(Optional::of)
                            .defaultIfEmpty(Optional.<CardStatement>empty())
                            .flatMap(existing -> statements.upsert(access.workspaceId(), CardStatement.of(card, parsed,
                                            command.closingDate(), command.dueDate(), command.statementAmount(),
                                            command.minimumPayment(), existing.map(CardStatement::paidAt).orElse(null))
                                            .withExtra(command.extraAmount(), command.totalAmount(), card.currency()))
                                    .flatMap(saved -> announce(access, existing.orElse(null), saved).thenReturn(saved))))))
                    .doOnSuccess(saved -> log.info("Estado de cuenta guardado user={} workspace={} cuenta={} periodo={}",
                            access.userId().value(), access.workspaceId().value(), accountId, parsed));
        });
    }

    /** Un estado de cuenta se reconoce por su tarjeta y su periodo: por eso el periodo va siempre. */
    private Mono<Void> announce(WorkspaceAccess access, CardStatement before, CardStatement after) {
        Map<String, Object> fields = ChangeSet.between(before, after);
        if (fields.isEmpty()) {
            return Mono.empty();
        }
        fields.put("period", Map.of("after", after.period().toString()));
        return changes.record(access.workspaceId(), access.userId(), "card_statement", after.accountId(),
                before == null ? ChangeLog.CREATE : ChangeLog.UPDATE, fields);
    }

    private Mono<Void> requireExtra(WorkspaceAccess access, UUID cardId, StatementCommand command) {
        return command.extraAmount() == null ? Mono.empty() : accounts.findExtraOf(access.workspaceId(), cardId)
                .switchIfEmpty(Mono.error(() -> new ValidationException("extraAmount", "Esta tarjeta no acepta otra moneda")))
                .then();
    }
}
