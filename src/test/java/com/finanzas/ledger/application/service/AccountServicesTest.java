package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.support.Expect;
import com.finanzas.ledger.application.port.in.AccountCommand;
import com.finanzas.ledger.domain.Account;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class AccountServicesTest {

    private final LedgerScenario s = new LedgerScenario();

    // ---- crear ----

    @Test
    void crea_una_cuenta_en_el_espacio_con_los_datos_enviados() {
        Account a = s.createAccount(s.editor(), s.cash("  Mi efectivo "));

        assertThat(a.name()).isEqualTo("Mi efectivo");
        assertThat(a.workspaceId()).isEqualTo(s.ws1);
        assertThat(a.currency().getCurrencyCode()).isEqualTo("PEN");
        assertThat(a.openingBalance().amount()).isEqualByComparingTo("1300");
        assertThat(a.archived()).isFalse();
        assertThat(s.accounts.all()).containsExactly(a);
    }

    @Test
    void el_saldo_inicial_por_defecto_es_cero_y_la_moneda_se_normaliza() {
        Account a = s.createAccount(s.owner(), new AccountCommand("Billetera", "cash", null, " usd ", null, null, null, null, null));
        assertThat(a.openingBalance().amount()).isEqualByComparingTo("0");
        assertThat(a.currency().getCurrencyCode()).isEqualTo("USD");
    }

    @Test
    void crea_una_tarjeta_con_corte_pago_y_limite() {
        Account a = s.createAccount(s.editor(), s.card("Crédito BCP"));
        assertThat(a.isCreditCard()).isTrue();
        assertThat(a.closingDay()).isEqualTo(20);
        assertThat(a.dueDay()).isEqualTo(15);
        assertThat(a.creditLimit().amount()).isEqualByComparingTo("3000");
        assertThat(a.paymentUrl()).isEqualTo("https://www.bcp.com.pe");
    }

    @Test
    void el_nombre_repetido_en_el_espacio_es_account_name_taken_sin_distinguir_mayusculas() {
        s.createAccount(s.editor(), s.cash("Mi efectivo"));
        BusinessRuleException e = Expect.thrown(BusinessRuleException.class,
                () -> s.manageAccounts.create(s.editor(), s.cash("MI EFECTIVO")).block());
        assertThat(e.code()).isEqualTo("ACCOUNT_NAME_TAKEN");
        assertThat(s.accounts.all()).hasSize(1);
    }

    @Test
    void el_mismo_nombre_se_permite_en_otro_espacio() {
        s.createAccount(s.editor(), s.cash("Mi efectivo"));
        Account other = s.createAccount(s.access(s.ws2, WorkspaceRole.OWNER), s.cash("Mi efectivo"));
        assertThat(other.workspaceId()).isEqualTo(s.ws2);
    }

    @Test
    void una_carrera_que_rechaza_el_indice_unico_tambien_es_account_name_taken() {
        s.accounts.failNextSaveWithDuplicate();
        BusinessRuleException e = Expect.thrown(BusinessRuleException.class,
                () -> s.manageAccounts.create(s.editor(), s.cash("Mi efectivo")).block());
        assertThat(e.code()).isEqualTo("ACCOUNT_NAME_TAKEN");
    }

    @Test
    void los_campos_de_tarjeta_en_otra_cuenta_son_card_fields_not_allowed() {
        BusinessRuleException e = Expect.thrown(BusinessRuleException.class, () -> s.manageAccounts.create(s.editor(),
                new AccountCommand("Efectivo", "CASH", null, "PEN", null, null, 20, null, null)).block());
        assertThat(e.code()).isEqualTo("CARD_FIELDS_NOT_ALLOWED");
        assertThat(s.accounts.all()).isEmpty();
    }

    @Test
    void datos_invalidos_responden_validation_error_con_el_campo() {
        String[][] cases = {
                {"", "CASH", "PEN", "name"},
                {"A", "OTRO", "PEN", "type"},
                {"A", null, "PEN", "type"},
                {"A", "CASH", "ZZZ9", "currency"},
                {"A", "CASH", "XXX", "currency"},
                {"A", "CASH", null, "currency"},
        };
        for (String[] c : cases) {
            ValidationException e = Expect.thrown(ValidationException.class, () -> s.manageAccounts.create(s.editor(),
                    new AccountCommand(c[0], c[1], null, c[2], null, null, null, null, null)).block());
            assertThat(e.field()).isEqualTo(c[3]);
        }
        assertThat(s.accounts.all()).isEmpty();
    }

    @Test
    void un_visualizador_no_puede_crear_y_no_se_guarda_nada() {
        ForbiddenException e = Expect.thrown(ForbiddenException.class, () -> s.manageAccounts.create(s.viewer(), s.cash("A")).block());
        assertThat(e.code()).isEqualTo("ROLE_INSUFFICIENT");
        assertThat(s.accounts.all()).isEmpty();
    }

    // ---- editar ----

    @Test
    void edita_los_datos_y_conserva_el_saldo_si_no_se_envia() {
        Account a = s.createAccount(s.editor(), s.cash("Efectivo"));

        Account updated = s.manageAccounts.update(s.editor(), a.id(),
                new AccountCommand("Caja chica", "CASH", null, "PEN", null, null, null, null, null)).block();

        assertThat(updated.id()).isEqualTo(a.id());
        assertThat(updated.name()).isEqualTo("Caja chica");
        assertThat(updated.openingBalance().amount()).isEqualByComparingTo("1300");
        assertThat(s.accounts.all()).hasSize(1);
    }

    @Test
    void editar_con_un_nombre_de_otra_cuenta_es_account_name_taken_pero_con_el_propio_no() {
        Account a = s.createAccount(s.editor(), s.cash("Efectivo"));
        s.createAccount(s.editor(), s.cash("Banco"));

        assertThat(Expect.thrown(BusinessRuleException.class, () -> s.manageAccounts.update(s.editor(), a.id(), s.cash("banco")).block()).code())
                .isEqualTo("ACCOUNT_NAME_TAKEN");
        assertThat(s.manageAccounts.update(s.editor(), a.id(), s.cash("EFECTIVO")).block().name()).isEqualTo("EFECTIVO");
    }

    @Test
    void con_movimientos_no_se_cambia_la_moneda_ni_que_sea_tarjeta_pero_si_la_etiqueta() {
        Account a = s.createAccount(s.editor(), s.cash("Efectivo"));
        s.usage.accountHasTransactions(a.id());

        AccountCommand toUsd = new AccountCommand("Efectivo", "CASH", null, "USD", null, null, null, null, null);
        AccountCommand toCard = new AccountCommand("Efectivo", "CREDIT_CARD", null, "PEN", null, null, null, null, null);
        assertThat(Expect.thrown(BusinessRuleException.class, () -> s.manageAccounts.update(s.editor(), a.id(), toUsd).block()).code())
                .isEqualTo("ACCOUNT_HAS_TRANSACTIONS");
        assertThat(Expect.thrown(BusinessRuleException.class, () -> s.manageAccounts.update(s.editor(), a.id(), toCard).block()).code())
                .isEqualTo("ACCOUNT_HAS_TRANSACTIONS");
        assertThat(s.accounts.all().get(0).currency().getCurrencyCode()).isEqualTo("PEN");

        AccountCommand toSavings = new AccountCommand("Efectivo", "SAVINGS", null, "PEN", null, null, null, null, null);
        assertThat(s.manageAccounts.update(s.editor(), a.id(), toSavings).block().type().name()).isEqualTo("SAVINGS");
        // renombrar sí se puede aunque tenga movimientos
        assertThat(s.manageAccounts.update(s.editor(), a.id(), s.cash("Caja")).block().name()).isEqualTo("Caja");
    }

    @Test
    void sin_movimientos_si_se_cambia_la_moneda_o_el_tipo() {
        Account a = s.createAccount(s.editor(), s.cash("Efectivo"));
        Account updated = s.manageAccounts.update(s.editor(), a.id(),
                new AccountCommand("Efectivo", "SAVINGS", null, "USD", new BigDecimal("10"), null, null, null, null)).block();
        assertThat(updated.currency().getCurrencyCode()).isEqualTo("USD");
        assertThat(updated.type().name()).isEqualTo("SAVINGS");
    }

    @Test
    void pasar_a_una_cuenta_normal_con_campos_de_tarjeta_es_card_fields_not_allowed() {
        Account card = s.createAccount(s.editor(), s.card("Crédito"));
        BusinessRuleException e = Expect.thrown(BusinessRuleException.class, () -> s.manageAccounts.update(s.editor(), card.id(),
                new AccountCommand("Crédito", "SAVINGS", null, "PEN", null, null, 20, 15, new BigDecimal("3000"))).block());
        assertThat(e.code()).isEqualTo("CARD_FIELDS_NOT_ALLOWED");
    }

    @Test
    void editar_lo_que_no_existe_o_es_de_otro_espacio_es_404_y_un_visualizador_no_puede() {
        Account a = s.createAccount(s.editor(), s.cash("Efectivo"));
        assertThat(Expect.thrown(NotFoundException.class, () -> s.manageAccounts.update(s.editor(), UUID.randomUUID(), s.cash("X")).block()).code())
                .isEqualTo("NOT_FOUND");
        assertThat(Expect.thrown(NotFoundException.class,
                () -> s.manageAccounts.update(s.access(s.ws2, WorkspaceRole.OWNER), a.id(), s.cash("X")).block()).code()).isEqualTo("NOT_FOUND");
        assertThat(Expect.thrown(ForbiddenException.class, () -> s.manageAccounts.update(s.viewer(), a.id(), s.cash("X")).block()).code())
                .isEqualTo("ROLE_INSUFFICIENT");
    }

    // ---- consultar ----

    @Test
    void cualquier_miembro_lista_y_consulta_en_el_orden_de_creacion() {
        Account first = s.createAccount(s.editor(), s.cash("Mi efectivo"));
        Account second = s.createAccount(s.editor(), s.cash("Billetera"));

        List<Account> list = s.accountQuery.list(s.viewer(), false).collectList().block();
        assertThat(list).extracting(Account::id).containsExactly(first.id(), second.id());
        assertThat(s.accountQuery.get(s.viewer(), second.id()).block().name()).isEqualTo("Billetera");
    }

    @Test
    void las_archivadas_solo_salen_con_include_archived() {
        Account a = s.createAccount(s.editor(), s.cash("Vieja"));
        s.createAccount(s.editor(), s.cash("Activa"));
        s.usage.accountHasTransactions(a.id());
        s.manageAccounts.delete(s.editor(), a.id()).block();

        assertThat(s.accountQuery.list(s.viewer(), false).collectList().block()).extracting(Account::name).containsExactly("Activa");
        assertThat(s.accountQuery.list(s.viewer(), true).collectList().block()).extracting(Account::name).containsExactly("Vieja", "Activa");
    }

    @Test
    void un_espacio_no_ve_las_cuentas_de_otro() {
        Account a = s.createAccount(s.editor(), s.cash("Mi efectivo"));
        var other = s.access(s.ws2, WorkspaceRole.OWNER);

        assertThat(s.accountQuery.list(other, true).collectList().block()).isEmpty();
        assertThat(Expect.thrown(NotFoundException.class, () -> s.accountQuery.get(other, a.id()).block()).code()).isEqualTo("NOT_FOUND");
    }

    // ---- borrar ----

    @Test
    void sin_movimientos_se_borra_y_deja_de_existir() {
        Account a = s.createAccount(s.editor(), s.cash("Efectivo"));

        s.manageAccounts.delete(s.editor(), a.id()).block();

        assertThat(s.accounts.isDeleted(a.id())).isTrue();
        assertThat(s.accountQuery.list(s.viewer(), true).collectList().block()).isEmpty();
        assertThat(Expect.thrown(NotFoundException.class, () -> s.accountQuery.get(s.viewer(), a.id()).block()).code()).isEqualTo("NOT_FOUND");
        // y su nombre queda libre
        assertThat(s.createAccount(s.editor(), s.cash("Efectivo")).name()).isEqualTo("Efectivo");
    }

    @Test
    void con_movimientos_se_archiva_en_vez_de_borrarse() {
        Account a = s.createAccount(s.editor(), s.cash("Efectivo"));
        s.usage.accountHasTransactions(a.id());

        s.manageAccounts.delete(s.editor(), a.id()).block();

        assertThat(s.accounts.isDeleted(a.id())).isFalse();
        assertThat(s.accountQuery.get(s.viewer(), a.id()).block().archived()).isTrue();
    }

    @Test
    void una_cuenta_usada_por_otro_modulo_no_se_borra_ni_se_archiva() {
        Account a = s.createAccount(s.editor(), s.cash("Efectivo"));
        s.contributors.add((workspaceId, accountId) -> Mono.just(false));
        s.contributors.add((workspaceId, accountId) -> Mono.just(accountId.equals(a.id())));

        ConflictException e = Expect.thrown(ConflictException.class, () -> s.manageAccounts.delete(s.editor(), a.id()).block());

        assertThat(e.code()).isEqualTo("ACCOUNT_IN_USE");
        assertThat(s.accounts.isDeleted(a.id())).isFalse();
        assertThat(s.accountQuery.get(s.viewer(), a.id()).block().archived()).isFalse();
    }

    @Test
    void sin_modulos_que_la_usen_la_guarda_responde_que_no_esta_en_uso() {
        assertThat(new AccountUsageGuard(List.of()).isInUse(s.ws1, UUID.randomUUID()).block()).isFalse();
    }

    @Test
    void borrar_exige_editor_y_la_cuenta_del_espacio() {
        Account a = s.createAccount(s.editor(), s.cash("Efectivo"));
        assertThat(Expect.thrown(ForbiddenException.class, () -> s.manageAccounts.delete(s.viewer(), a.id()).block()).code())
                .isEqualTo("ROLE_INSUFFICIENT");
        assertThat(Expect.thrown(NotFoundException.class,
                () -> s.manageAccounts.delete(s.access(s.ws2, WorkspaceRole.OWNER), a.id()).block()).code()).isEqualTo("NOT_FOUND");
        assertThat(Expect.thrown(NotFoundException.class, () -> s.manageAccounts.delete(s.editor(), UUID.randomUUID()).block()).code())
                .isEqualTo("NOT_FOUND");
        assertThat(s.accounts.isDeleted(a.id())).isFalse();
    }

    // ---- reactivar ----

    @Test
    void una_cuenta_archivada_se_reactiva_con_sus_datos() {
        Account a = s.createAccount(s.editor(), s.cash("Efectivo"));
        s.usage.accountHasTransactions(a.id());
        s.manageAccounts.delete(s.editor(), a.id()).block();

        assertThat(s.manageAccounts.restore(s.editor(), a.id()).block()).isEqualTo(a);
        assertThat(s.accountQuery.list(s.viewer(), false).collectList().block()).containsExactly(a);
        // Repetirlo no hace nada
        assertThat(s.manageAccounts.restore(s.editor(), a.id()).block()).isEqualTo(a);
    }

    @Test
    void reactivar_exige_editor_y_una_cuenta_del_espacio() {
        Account a = s.createAccount(s.editor(), s.cash("Efectivo"));
        assertThat(Expect.thrown(ForbiddenException.class, () -> s.manageAccounts.restore(s.viewer(), a.id()).block()).code())
                .isEqualTo("ROLE_INSUFFICIENT");
        Expect.thrown(NotFoundException.class, () -> s.manageAccounts.restore(s.access(s.ws2, WorkspaceRole.OWNER), a.id()).block());
        s.manageAccounts.delete(s.editor(), a.id()).block();   // sin movimientos: borrada, no archivada
        Expect.thrown(NotFoundException.class, () -> s.manageAccounts.restore(s.editor(), a.id()).block());
    }
}
