package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.application.port.in.AccountCommand;
import com.finanzas.ledger.application.port.in.ManageAccountsUseCase;
import com.finanzas.ledger.application.port.out.AccountRepository;
import com.finanzas.ledger.application.port.out.AccountTypeRepository;
import com.finanzas.ledger.application.port.out.AccountUsagePort;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.domain.AccountType;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.util.Currency;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class ManageAccountsService implements ManageAccountsUseCase {

    private static final Logger log = LoggerFactory.getLogger(ManageAccountsService.class);

    private final AccountRepository accounts;
    private final AccountTypeRepository types;
    private final AccountUsagePort usage;
    private final AccountUsageGuard usageGuard;
    private final TransactionRunner tx;
    private final Clock clock;
    private final ChangeLog changes;

    ManageAccountsService(AccountRepository accounts, AccountTypeRepository types, AccountUsagePort usage,
                          AccountUsageGuard usageGuard, TransactionRunner tx, Clock clock, ChangeLog changes) {
        this.accounts = accounts;
        this.types = types;
        this.usage = usage;
        this.usageGuard = usageGuard;
        this.tx = tx;
        this.clock = clock;
        this.changes = changes;
    }

    @Override
    public Mono<Account> create(WorkspaceAccess access, AccountCommand command) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            Currency currency = AccountInputs.currency(command.currency());
            Money opening = command.openingBalance() == null
                    ? Money.zero(currency) : new Money(command.openingBalance(), currency);
            Account account = Account.create(access.workspaceId(), command.name(),
                    AccountType.parse(command.type(), "type"), command.customTypeId(), opening,
                    command.paymentUrl(), command.closingDay(), command.dueDay(), AccountInputs.money(command.creditLimit(), currency));
            return tx.inTransaction(requireType(account).then(Mono.defer(() -> accounts.existsLike(account)))
                            .flatMap(taken -> taken ? Mono.<Account>error(nameTaken()) : accounts.save(account))
                            .flatMap(saved -> changes.created(access, "account", saved.id(), saved).thenReturn(saved)))
                    .onErrorMap(DuplicateKeyException.class, e -> nameTaken())
                    .doOnSuccess(saved -> log.info("Cuenta creada user={} workspace={} cuenta={} tipo={} moneda={}",
                            access.userId().value(), access.workspaceId().value(), account.id(), account.type(),
                            currency.getCurrencyCode()));
        });
    }

    /** PUT reemplaza los datos editables; el saldo inicial, si no llega, se conserva. */
    @Override
    public Mono<Account> update(WorkspaceAccess access, UUID accountId, AccountCommand command) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId workspaceId = access.workspaceId();
            Currency currency = AccountInputs.currency(command.currency());
            AccountType type = AccountType.parse(command.type(), "type");
            return tx.inTransaction(accounts.findByIdForUpdate(workspaceId, accountId)
                            .switchIfEmpty(Mono.error(() -> new NotFoundException("La cuenta")))
                            .flatMap(current -> {
                                Money opening = new Money(command.openingBalance() == null
                                        ? current.openingBalance().amount() : command.openingBalance(), currency);
                                Account updated = current.withChanges(command.name(), type, command.customTypeId(),
                                        opening, command.paymentUrl(), command.closingDay(), command.dueDay(),
                                        AccountInputs.money(command.creditLimit(), currency));
                                Mono<Boolean> hasMovements = current.changesCurrencyOrCard(updated)
                                        ? usage.hasTransactions(workspaceId, accountId) : Mono.just(false);
                                Mono<Boolean> inUse = current.changesCurrencyOrCard(updated)
                                        ? usageGuard.isInUse(workspaceId, accountId) : Mono.just(false);
                                return requireType(updated).then(inUse).flatMap(used -> used
                                                ? Mono.<Boolean>error(new ConflictException("ACCOUNT_IN_USE",
                                                "No se puede cambiar la moneda, ni que sea tarjeta, de una cuenta con reglas recurrentes, planes de cuotas o metas activos"))
                                                : hasMovements)
                                        .flatMap(has -> has
                                                ? Mono.<Boolean>error(new BusinessRuleException("ACCOUNT_HAS_TRANSACTIONS",
                                                "No se puede cambiar la moneda, ni que sea tarjeta, de una cuenta que ya tiene movimientos"))
                                                : accounts.existsLike(updated))
                                        .flatMap(taken -> taken ? Mono.<Account>error(nameTaken()) : accounts.update(updated))
                                        .flatMap(saved -> changes.updated(access, "account", accountId, current, saved).thenReturn(saved));
                            }))
                    .onErrorMap(DuplicateKeyException.class, e -> nameTaken())
                    .doOnSuccess(updated -> log.info("Cuenta actualizada user={} workspace={} cuenta={}",
                            access.userId().value(), workspaceId.value(), accountId));
        });
    }

    @Override
    public Mono<Void> delete(WorkspaceAccess access, UUID accountId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId workspaceId = access.workspaceId();
            return tx.inTransaction(accounts.findByIdForUpdate(workspaceId, accountId)
                            .switchIfEmpty(Mono.error(() -> new NotFoundException("La cuenta")))
                            .flatMap(account -> usageGuard.isInUse(workspaceId, accountId).flatMap(inUse -> inUse
                                    ? Mono.<Void>error(new ConflictException("ACCOUNT_IN_USE",
                                    "La cuenta se usa en reglas recurrentes, planes de cuotas o metas activos"))
                                    : usage.hasTransactions(workspaceId, accountId).flatMap(has -> has
                                    ? accounts.update(account.archive())
                                            .flatMap(archived -> changes.updated(access, "account", accountId, account, archived))
                                    : accounts.markDeleted(workspaceId, accountId, clock.instant())
                                            .then(Mono.defer(() -> changes.deleted(access, "account", accountId, account)))))))
                    .doOnSuccess(done -> log.info("Cuenta borrada o archivada user={} workspace={} cuenta={}",
                            access.userId().value(), workspaceId.value(), accountId));
        });
    }

    @Override
    public Mono<Account> restore(WorkspaceAccess access, UUID accountId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return tx.inTransaction(accounts.findByIdForUpdate(access.workspaceId(), accountId)
                            .switchIfEmpty(Mono.error(() -> new NotFoundException("La cuenta")))
                            .flatMap(account -> !account.archived() ? Mono.just(account)
                                    : accounts.update(account.reactivate())
                                            .flatMap(active -> changes.updated(access, "account", accountId, account, active)
                                                    .thenReturn(active))))
                    .doOnSuccess(done -> log.info("Cuenta reactivada user={} workspace={} cuenta={}",
                            access.userId().value(), access.workspaceId().value(), accountId));
        });
    }

    /** Un tipo propio tiene que existir en el espacio, y seguir ahí al guardar. */
    private Mono<Void> requireType(Account account) {
        return account.customTypeId() == null ? Mono.empty()
                : types.findByIdForShare(account.workspaceId(), account.customTypeId())
                        .switchIfEmpty(Mono.error(() -> new ValidationException("customTypeId", "El tipo de cuenta no existe")))
                        .then();
    }

    private static BusinessRuleException nameTaken() {
        return new BusinessRuleException("ACCOUNT_NAME_TAKEN", "Ya existe una cuenta con ese nombre, tipo y moneda");
    }
}
