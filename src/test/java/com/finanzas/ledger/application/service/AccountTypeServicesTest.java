package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.api.AccountName;
import com.finanzas.ledger.application.port.in.AccountCommand;
import com.finanzas.ledger.domain.CustomAccountType;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.identity.support.Expect;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountTypeServicesTest {

    private final LedgerScenario s = new LedgerScenario();

    private CustomAccountType type(String name) {
        return s.manageTypes.create(s.editor(), name).block();
    }

    private static AccountCommand account(String name, String type, UUID customTypeId, String currency) {
        return new AccountCommand(name, type, customTypeId, currency, null, null, null, null, null);
    }

    private String taken(String name) {
        return Expect.thrown(BusinessRuleException.class, () -> type(name)).code();
    }

    @Test
    void crea_y_renombra_sin_repetir_nombres_ni_los_que_trae_la_app() {
        CustomAccountType box = type(" Caja ");
        assertThat(box.name()).isEqualTo("Caja");
        assertThat(taken("CAJA")).isEqualTo("ACCOUNT_TYPE_NAME_TAKEN");
        assertThat(taken("efectivo")).isEqualTo("ACCOUNT_TYPE_NAME_TAKEN");
        assertThat(taken("Tarjeta de crédito")).isEqualTo("ACCOUNT_TYPE_NAME_TAKEN");
        assertThat(taken("savings account")).isEqualTo("ACCOUNT_TYPE_NAME_TAKEN");
        assertThat(Expect.thrown(ValidationException.class, () -> type("x".repeat(41))).field()).isEqualTo("name");
        assertThat(s.manageTypes.rename(s.editor(), box.id(), "caja").block().name()).isEqualTo("caja");
        type("Inversión");
        assertThat(Expect.thrown(BusinessRuleException.class, () -> s.manageTypes.rename(s.editor(), box.id(), "inversión").block()).code())
                .isEqualTo("ACCOUNT_TYPE_NAME_TAKEN");
        assertThat(s.manageTypes.list(s.viewer()).map(CustomAccountType::name).collectList().block()).containsExactly("caja", "Inversión");
        assertThat(s.manageTypes.list(s.access(s.ws2, WorkspaceRole.OWNER)).collectList().block()).isEmpty();
    }

    @Test
    void un_visualizador_no_los_cambia() {
        CustomAccountType box = type("Caja");
        Expect.thrown(ForbiddenException.class, () -> s.manageTypes.create(s.viewer(), "Otro").block());
        Expect.thrown(ForbiddenException.class, () -> s.manageTypes.rename(s.viewer(), box.id(), "Otro").block());
        Expect.thrown(ForbiddenException.class, () -> s.manageTypes.delete(s.viewer(), box.id()).block());
    }

    @Test
    void no_se_borra_mientras_lo_use_una_cuenta_aunque_este_archivada() {
        CustomAccountType box = type("Caja");
        UUID id = s.manageAccounts.create(s.editor(), account("Ahorro en casa", "CUSTOM", box.id(), "PEN")).block().id();
        s.usage.accountHasTransactions(id);
        s.manageAccounts.delete(s.editor(), id).block();
        assertThat(Expect.thrown(ConflictException.class, () -> s.manageTypes.delete(s.editor(), box.id()).block()).code())
                .isEqualTo("ACCOUNT_TYPE_IN_USE");
        s.manageAccounts.update(s.editor(), id, account("Ahorro en casa", "SAVINGS", null, "PEN")).block();
        s.manageTypes.delete(s.editor(), box.id()).block();
        assertThat(s.manageTypes.list(s.editor()).collectList().block()).isEmpty();
        Expect.thrown(NotFoundException.class, () -> s.manageTypes.delete(s.editor(), box.id()).block());
    }

    @Test
    void una_cuenta_no_usa_un_tipo_que_no_existe_o_de_otro_espacio() {
        CustomAccountType foreign = s.manageTypes.create(s.access(s.ws2, WorkspaceRole.OWNER), "Caja").block();
        for (UUID id : new UUID[] {foreign.id(), UUID.randomUUID()}) {
            assertThat(Expect.thrown(ValidationException.class,
                    () -> s.manageAccounts.create(s.editor(), account("A", "CUSTOM", id, "PEN")).block()).field()).isEqualTo("customTypeId");
        }
        assertThat(s.accounts.all()).isEmpty();
    }

    @Test
    void el_mismo_nombre_vale_con_otro_tipo_o_moneda_y_en_un_archivo_se_distinguen() {
        CustomAccountType box = type("Caja");
        s.manageAccounts.create(s.editor(), account("Interbank", "CREDIT_CARD", null, "PEN")).block();
        s.manageAccounts.create(s.editor(), account("Interbank", "SAVINGS", null, "PEN")).block();
        s.manageAccounts.create(s.editor(), account("INTERBANK", "SAVINGS", null, "USD")).block();
        s.manageAccounts.create(s.editor(), account("Interbank", "CUSTOM", box.id(), "PEN")).block();
        s.manageAccounts.create(s.editor(), account("Billetera", "CASH", null, "PEN")).block();
        assertThat(Expect.thrown(BusinessRuleException.class,
                () -> s.manageAccounts.create(s.editor(), account("interbank", "CUSTOM", box.id(), "PEN")).block()).code()).isEqualTo("ACCOUNT_NAME_TAKEN");
        assertThat(s.catalog.accounts(s.viewer()).map(AccountName::label).collectList().block()).containsExactly(
                "Interbank (Tarjeta de crédito PEN)", "Interbank (Cuenta de ahorro PEN)", "INTERBANK (Cuenta de ahorro USD)",
                "Interbank (Caja PEN)", "Billetera");
        assertThat(s.catalog.accounts(s.viewer()).map(AccountName::englishLabel).collectList().block()).containsExactly(
                "Interbank (Credit card PEN)", "Interbank (Savings account PEN)", "INTERBANK (Savings account USD)",
                "Interbank (Caja PEN)", "Billetera");
    }
}
