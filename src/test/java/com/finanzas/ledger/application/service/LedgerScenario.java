package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.CardCriterion;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettings;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.identity.support.PassThroughTransactionRunner;
import com.finanzas.identity.support.RecordingEventPublisher;
import com.finanzas.identity.support.TestClock;
import com.finanzas.ledger.api.AccountUsageContributor;
import com.finanzas.ledger.api.CategoryUsageContributor;
import com.finanzas.ledger.api.ProjectLinkValidator;
import com.finanzas.ledger.api.TransactionDeletionParticipant;
import com.finanzas.ledger.api.TransactionUpdateParticipant;
import com.finanzas.ledger.application.port.in.AccountCommand;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.support.FakeBalanceQuery;
import com.finanzas.ledger.support.FakeLedgerUsage;
import com.finanzas.ledger.support.InMemoryAccountRepository;
import com.finanzas.ledger.support.InMemoryAccountTypeRepository;
import com.finanzas.ledger.support.InMemoryCardStatementRepository;
import com.finanzas.ledger.support.InMemoryCategoryRepository;
import com.finanzas.ledger.support.InMemoryExchangeRateRepository;
import com.finanzas.ledger.support.InMemoryTransactionRepository;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Cablea en memoria los casos de uso de cuentas, estados de tarjeta y categorías. Hay dos espacios para probar el aislamiento. */
class LedgerScenario {

    final WorkspaceId ws1 = new WorkspaceId(UUID.randomUUID());
    final WorkspaceId ws2 = new WorkspaceId(UUID.randomUUID());
    private final UserId user = new UserId(UUID.randomUUID());

    final TestClock clock = new TestClock();
    final InMemoryAccountRepository accounts = new InMemoryAccountRepository();
    final InMemoryAccountTypeRepository accountTypes = new InMemoryAccountTypeRepository(accounts);
    final InMemoryCategoryRepository categories = new InMemoryCategoryRepository();
    final InMemoryCardStatementRepository statements = new InMemoryCardStatementRepository();
    final FakeLedgerUsage usage = new FakeLedgerUsage();
    final List<AccountUsageContributor> contributors = new ArrayList<>();
    final List<TransactionUpdateParticipant> updateParticipants = new ArrayList<>();
    final List<TransactionDeletionParticipant> deletionParticipants = new ArrayList<>();
    final List<CategoryUsageContributor> categoryContributors = new ArrayList<>();
    final PassThroughTransactionRunner tx = new PassThroughTransactionRunner();
    final InMemoryTransactionRepository transactions = new InMemoryTransactionRepository();
    final InMemoryExchangeRateRepository rates = new InMemoryExchangeRateRepository();
    final FakeBalanceQuery balanceQuery = new FakeBalanceQuery();
    final RecordingEventPublisher events = new RecordingEventPublisher();
    /** Hogar (ws1) tiene moneda base PEN y Negocio (ws2) USD; los dos en la zona horaria de Lima. */
    final WorkspaceSettingsProvider settings = id -> Mono.just(new WorkspaceSettings(id,
            Currency.getInstance(id.equals(ws2) ? "USD" : "PEN"), ZoneId.of("America/Lima"),
            DayOfWeek.MONDAY, CardCriterion.ON_PAYMENT));

    final AccountUsageGuard guard = new AccountUsageGuard(contributors);
    final RecordingEventPublisher changeEvents = new RecordingEventPublisher();
    final ChangeLog changes = new ChangeLog(changeEvents, tx, clock);
    final ManageAccountsService manageAccounts = new ManageAccountsService(accounts, accountTypes, usage, guard, tx, clock, changes);
    final ManageAccountTypesService manageTypes = new ManageAccountTypesService(accountTypes, tx, clock, changes);
    final LedgerCatalogService catalog = new LedgerCatalogService(accounts, accountTypes, categories);
    final AccountQueryService accountQuery = new AccountQueryService(accounts);
    final CardFinder cards = new CardFinder(accounts);
    final ManageStatementsService manageStatements = new ManageStatementsService(accounts, cards, statements, changes);
    final ManageExtraCurrencyService extraCurrency = new ManageExtraCurrencyService(accounts, cards, tx, changes);
    final ListCategoriesService listCategories = new ListCategoriesService(categories);
    final ManageCategoriesService manageCategories = new ManageCategoriesService(categories,
            new CategoryUsageGuard(usage, categoryContributors), tx, clock, changes);

    final LedgerContext context = new LedgerContext(settings, clock);
    final ExchangeRateLookup lookup = new ExchangeRateLookup(rates);
    final TransactionAssembler assembler = new TransactionAssembler(accounts, categories, lookup);
    final List<ProjectLinkValidator> projectLinkValidators = new ArrayList<>();
    final ProjectLinks projectLinks = new ProjectLinks(projectLinkValidators);
    final RegisterTransactionService register = new RegisterTransactionService(context, assembler, projectLinks, transactions, tx, events, clock, changes);
    final UpdateTransactionService update = new UpdateTransactionService(context, assembler, projectLinks, transactions, tx, updateParticipants, events, clock, changes);
    final TransactionRemover remover = new TransactionRemover(transactions, deletionParticipants, clock, changes);
    final DeleteTransactionService delete = new DeleteTransactionService(remover, tx);
    final PurgeAccountService purge = new PurgeAccountService(accounts, transactions, remover, guard, tx, clock, changes);
    final ConfirmTransactionService confirm = new ConfirmTransactionService(context, transactions, tx, events, clock, changes);
    final TransactionQueryService transactionQuery = new TransactionQueryService(transactions, accounts);
    final PayCardService payCard = new PayCardService(cards, accounts, statements, register, tx);
    final AccountBalancesService balances = new AccountBalancesService(context, balanceQuery, lookup);
    final ExchangeRatesService exchangeRates = new ExchangeRatesService(rates, changes);
    final LedgerFacadeService facade = new LedgerFacadeService(register, assembler, accounts, lookup, listCategories,
            manageCategories, transactions, new PendingFollower(context, assembler, accounts, transactions, changes), clock, changes);

    WorkspaceAccess access(WorkspaceId workspace, WorkspaceRole role) {
        return new WorkspaceAccess(workspace, user, role);
    }

    WorkspaceAccess owner() {
        return access(ws1, WorkspaceRole.OWNER);
    }

    WorkspaceAccess editor() {
        return access(ws1, WorkspaceRole.EDITOR);
    }

    WorkspaceAccess viewer() {
        return access(ws1, WorkspaceRole.VIEWER);
    }

    AccountCommand cash(String name) {
        return new AccountCommand(name, "CASH", null, "PEN", new BigDecimal("1300"), null, null, null, null);
    }

    AccountCommand card(String name) {
        return new AccountCommand(name, "CREDIT_CARD", null, "PEN", null, "https://www.bcp.com.pe", 20, 15, new BigDecimal("3000"));
    }

    /** Crea una cuenta con el caso de uso real. */
    Account createAccount(WorkspaceAccess access, AccountCommand command) {
        return manageAccounts.create(access, command).block();
    }
}
