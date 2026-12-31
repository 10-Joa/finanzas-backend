package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.application.port.in.CardPayment;
import com.finanzas.ledger.application.port.in.CardPaymentCommand;
import com.finanzas.ledger.application.port.in.PayCardUseCase;
import com.finanzas.ledger.application.port.in.RegisterTransactionUseCase;
import com.finanzas.ledger.application.port.in.TransactionCommand;
import com.finanzas.ledger.application.port.out.AccountRepository;
import com.finanzas.ledger.application.port.out.CardStatementRepository;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.domain.CardCycles;
import com.finanzas.ledger.domain.Idempotency;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class PayCardService implements PayCardUseCase {

    /** Lo que se añade a la clave para cada movimiento; la más larga tiene que caber en {@link Idempotency#MAX_KEY_LENGTH}. */
    private static final String INTEREST = ":interest";
    private static final String EXTRA = ":extra";

    private final CardFinder cards;
    private final AccountRepository accounts;
    private final CardStatementRepository statements;
    private final RegisterTransactionUseCase register;
    private final TransactionRunner tx;

    PayCardService(CardFinder cards, AccountRepository accounts, CardStatementRepository statements,
                   RegisterTransactionUseCase register, TransactionRunner tx) {
        this.cards = cards;
        this.accounts = accounts;
        this.statements = statements;
        this.register = register;
        this.tx = tx;
    }

    @Override
    public Mono<CardPayment> pay(WorkspaceAccess access, UUID cardId, CardPaymentCommand c, String idempotencyKey) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            validate(c);
            String key = Idempotency.cleanKey(idempotencyKey);
            if (key != null && key.length() + INTEREST.length() > Idempotency.MAX_KEY_LENGTH) {
                throw new ValidationException("Idempotency-Key", "La clave admite hasta " + (Idempotency.MAX_KEY_LENGTH - INTEREST.length()) + " caracteres");
            }
            WorkspaceId ws = access.workspaceId();
            return tx.inTransaction(cards.require(ws, cardId).flatMap(card -> requireSameCurrency(ws, card, c.fromAccountId())
                    .then(Mono.defer(() -> requireExtra(ws, card, c)))
                    .then(Mono.defer(() -> interest(access, card, c, key)))
                    .then(Mono.defer(() -> register.register(access, transfer(c, c.amount(), cardId, null), key)))
                    .flatMap(paid -> extra(access, card, c, key).map(extra -> new CardPayment(paid, extra))
                            .defaultIfEmpty(new CardPayment(paid, null)))));
        });
    }

    private static void validate(CardPaymentCommand c) {
        if (c.date() == null) {
            throw new ValidationException("date", "La fecha es obligatoria");
        }
        if (c.fromAccountId() == null) {
            throw new ValidationException("fromAccountId", "La cuenta es obligatoria");
        }
        if ((c.extraAmount() == null) != (c.extraCost() == null)) {
            throw new ValidationException(c.extraCost() == null ? "extraCost" : "extraAmount",
                    "Indica cuánto se paga en la otra moneda y cuánto cuesta");
        }
        if (c.interest() != null && (c.amount() == null || c.interest().compareTo(c.amount()) > 0)) {
            throw new ValidationException("interest", "Los intereses son parte de lo que se paga: no pueden ser más");
        }
    }

    /** Con otra moneda no se sabría cuánto costó cada parte. */
    private Mono<Void> requireSameCurrency(WorkspaceId ws, Account card, UUID fromId) {
        return accounts.findById(ws, fromId)
                .switchIfEmpty(Mono.error(() -> new ValidationException("fromAccountId", "La cuenta no existe en este espacio")))
                .flatMap(from -> from.isCreditCard() || !from.currency().equals(card.currency())
                        ? Mono.<Void>error(new ValidationException("fromAccountId",
                        "Paga desde una cuenta en la moneda de la tarjeta, que no sea otra tarjeta"))
                        : Mono.<Void>empty());
    }

    /** El banco los cobra en el corte: van en el periodo que se paga, no en el que está abierto. */
    private Mono<Void> interest(WorkspaceAccess access, Account card, CardPaymentCommand c, String key) {
        if (c.interest() == null) {
            return Mono.empty();
        }
        return statements.findByAccount(access.workspaceId(), card.id()).collectList().flatMap(saved -> {
            CardCycles cycles = new CardCycles(card, saved);
            LocalDate closing = cycles.closing(cycles.periodOf(c.date()).minusMonths(1));
            return register.register(access, new TransactionCommand("EXPENSE", closing, c.interest(), card.id(), null, null, null, null,
                    c.interestCategoryId(), c.interestNote(), null, null), key == null ? null : key + INTEREST);
        }).then();
    }

    private Mono<Void> requireExtra(WorkspaceId ws, Account card, CardPaymentCommand c) {
        return c.extraAmount() == null ? Mono.empty() : accounts.findExtraOf(ws, card.id())
                .switchIfEmpty(Mono.error(() -> new ValidationException("extraAmount", "Esta tarjeta no acepta otra moneda")))
                .then();
    }

    private Mono<Transaction> extra(WorkspaceAccess access, Account card, CardPaymentCommand c, String key) {
        return c.extraAmount() == null ? Mono.empty() : accounts.findExtraOf(access.workspaceId(), card.id())
                .flatMap(extra -> register.register(access, transfer(c, c.extraCost(), extra.id(), c.extraAmount()),
                        key == null ? null : key + EXTRA));
    }

    private static TransactionCommand transfer(CardPaymentCommand c, BigDecimal leaves, UUID to, BigDecimal arrives) {
        return new TransactionCommand("TRANSFER", c.date(), leaves, c.fromAccountId(), null, to, arrives, null, null, c.note(), null, null);
    }
}
