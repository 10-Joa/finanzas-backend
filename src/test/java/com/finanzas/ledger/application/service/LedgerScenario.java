package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.support.PassThroughTransactionRunner;
import com.finanzas.identity.support.TestClock;
import com.finanzas.ledger.api.AccountUsageContributor;
import com.finanzas.ledger.application.port.in.AccountCommand;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.support.FakeLedgerUsage;
import com.finanzas.ledger.support.InMemoryAccountRepository;
import com.finanzas.ledger.support.InMemoryCardStatementRepository;
import com.finanzas.ledger.support.InMemoryCategoryRepository;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Cablea en memoria los casos de uso de cuentas, estados de tarjeta y categorías. Hay dos espacios para probar el aislamiento. */
class LedgerScenario {

    final WorkspaceId ws1 = new WorkspaceId(UUID.randomUUID());
    final WorkspaceId ws2 = new WorkspaceId(UUID.randomUUID());
    private final UserId user = new UserId(UUID.randomUUID());

    final TestClock clock = new TestClock();
    final InMemoryAccountRepository accounts = new InMemoryAccountRepository();
    final InMemoryCategoryRepository categories = new InMemoryCategoryRepository();
    final InMemoryCardStatementRepository statements = new InMemoryCardStatementRepository();
    final FakeLedgerUsage usage = new FakeLedgerUsage();
    final List<AccountUsageContributor> contributors = new ArrayList<>();
    final PassThroughTransactionRunner tx = new PassThroughTransactionRunner();

    final AccountUsageGuard guard = new AccountUsageGuard(contributors);
    final ManageAccountsService manageAccounts = new ManageAccountsService(accounts, usage, guard, tx, clock);
    final AccountQueryService accountQuery = new AccountQueryService(accounts);
    final ManageStatementsService manageStatements = new ManageStatementsService(accounts, statements);
    final SeedDefaultCategoriesService seed = new SeedDefaultCategoriesService(categories, tx, clock);
    final ListCategoriesService listCategories = new ListCategoriesService(categories, seed);
    final ManageCategoriesService manageCategories = new ManageCategoriesService(categories, usage, tx, clock);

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
        return new AccountCommand(name, "CASH", "PEN", new BigDecimal("1300"), null, null, null, null);
    }

    AccountCommand card(String name) {
        return new AccountCommand(name, "CREDIT_CARD", "PEN", null, "https://www.bcp.com.pe", 20, 15, new BigDecimal("3000"));
    }

    /** Crea una cuenta con el caso de uso real. */
    Account createAccount(WorkspaceAccess access, AccountCommand command) {
        return manageAccounts.create(access, command).block();
    }
}
