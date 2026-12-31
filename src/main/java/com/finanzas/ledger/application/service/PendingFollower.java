package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.api.ScheduledData;
import com.finanzas.ledger.application.port.in.TransactionCommand;
import com.finanzas.ledger.application.port.out.AccountRepository;
import com.finanzas.ledger.application.port.out.TransactionRepository;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.ledger.domain.TransactionType;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.domain.BusinessRuleException;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Los movimientos por confirmar siguen a lo que los programó: si cambia, cambian. Lo que la persona corrigió a mano en uno
 * se respeta: ese dato ya no coincide con el que traía lo programado. Uno que nadie tocó ({@code version} 0) toma todo.
 */
@Component
class PendingFollower {

    private static final Logger log = LoggerFactory.getLogger(PendingFollower.class);

    private final LedgerContext context;
    private final TransactionAssembler assembler;
    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final ChangeLog changes;

    PendingFollower(LedgerContext context, TransactionAssembler assembler, AccountRepository accounts,
                    TransactionRepository transactions, ChangeLog changes) {
        this.context = context;
        this.assembler = assembler;
        this.accounts = accounts;
        this.transactions = transactions;
        this.changes = changes;
    }

    /** Dentro de la transacción de quien llama. La fecha y el estado no cambian. */
    Mono<Void> follow(WorkspaceAccess access, String keyPrefix, ScheduledData before, ScheduledData after) {
        return transactions.findPlannedIds(access.workspaceId(), keyPrefix).collectList()
                .filter(ids -> !ids.isEmpty())
                .flatMap(ids -> context.forWorkspace(access.workspaceId()).flatMap(ctx ->
                        accounts.findByIdForShare(access.workspaceId(), after.accountId()).map(Account::currency).flatMap(currency ->
                                Flux.fromIterable(ids)
                                        .concatMap(id -> followOne(access, id, before, after, currency, ctx)).then())));
    }

    /** Se vuelve a leer ya reservado: pudo confirmarse o borrarse mientras tanto. */
    private Mono<Void> followOne(WorkspaceAccess access, UUID id, ScheduledData before, ScheduledData after, Currency currency,
                                 LedgerContext.Ctx ctx) {
        return transactions.findByIdForUpdate(access.workspaceId(), id)
                .filter(t -> !t.isPosted() && !t.type().isTransfer())
                .flatMap(t -> {
                    TransactionCommand command = merge(t, before, after, currency);
                    return assembler.draft(access, command, new TransactionAssembler.Keep(command.accountId(), null, command.categoryId()), ctx)
                            .map(draft -> t.revise(draft, ctx.today(), ctx.base()))
                            .filter(revised -> !same(t, revised))
                            // Sin tipo de cambio no se puede pasar a esa cuenta: se queda como estaba y la regla sí se guarda
                            .onErrorResume(BusinessRuleException.class, error -> {
                                log.warn("Un pendiente no siguió a su regla workspace={} movimiento={}: {}",
                                        access.workspaceId().value(), id, error.code());
                                return Mono.empty();
                            })
                            .flatMap(revised -> transactions.update(revised)
                                    .then(Mono.defer(() -> changes.updated(access, "transaction", id, t, revised))));
                })
                .then();
    }

    private static TransactionCommand merge(Transaction t, ScheduledData before, ScheduledData after, Currency afterCurrency) {
        boolean untouched = t.version() == 0;
        UUID account = untouched || t.accountId().equals(before.accountId()) ? after.accountId() : t.accountId();
        Currency currency = account.equals(after.accountId()) ? afterCurrency : t.amount().currency();
        String type = t.type().name();
        UUID category = t.categoryId();
        // La categoría depende del tipo: si el tipo cambia, la corregida a mano ya no sirve
        boolean typeChanges = !after.type().equals(before.type());
        if (untouched || type.equals(before.type()) && (typeChanges || category.equals(before.categoryId()))) {
            type = after.type();
            category = after.categoryId();
        }
        boolean expense = TransactionType.EXPENSE.name().equals(type);
        return new TransactionCommand(type, t.date(), amount(t, before, after, currency, afterCurrency), account, t.status().name(),
                null, null, account.equals(t.accountId()) ? t.exchangeRate() : null, category,
                untouched || Objects.equals(t.note(), before.note()) ? after.note() : t.note(),
                expense ? t.projectId() : null, expense ? t.projectItemId() : null);
    }

    /** Un monto solo vale en su moneda: con otra se toma el de la regla, y el de la regla no va a una cuenta de otra moneda. */
    private static BigDecimal amount(Transaction t, ScheduledData before, ScheduledData after, Currency currency, Currency afterCurrency) {
        BigDecimal current = t.amount().amount();
        if (!currency.equals(t.amount().currency())) {
            return after.amount();
        }
        boolean follows = t.version() == 0 || current.compareTo(before.amount()) == 0;
        return follows && currency.equals(afterCurrency) ? after.amount() : current;
    }

    private static boolean same(Transaction a, Transaction b) {
        return a.type() == b.type() && a.amount().amount().compareTo(b.amount().amount()) == 0 && a.accountId().equals(b.accountId())
                && a.categoryId().equals(b.categoryId()) && Objects.equals(a.note(), b.note());
    }
}
