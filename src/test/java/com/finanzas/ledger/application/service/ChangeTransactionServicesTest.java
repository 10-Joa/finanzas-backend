package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.support.Expect;
import com.finanzas.ledger.application.port.in.AccountCommand;
import com.finanzas.ledger.application.port.in.TransactionCommand;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.ledger.domain.TransactionStatus;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Editar, borrar y confirmar movimientos. */
class ChangeTransactionServicesTest {

    private final TransactionFixture f = new TransactionFixture();
    private final LedgerScenario s = f.s;

    // ---- editar ----

    @Test
    void edita_todos_los_datos_conservando_identidad_autor_y_creacion() {
        Transaction original = f.register(f.expense("31.10"));
        s.events.published().clear();

        TransactionCommand changed = new TransactionCommand("EXPENSE", LocalDate.of(2026, 12, 5), new BigDecimal("45"), f.bank.id(), null, null, null, null,
                f.food.id(), "Corregido", null, null);
        Transaction updated = s.update.update(s.editor(), original.id(), changed).block();

        assertThat(updated.id()).isEqualTo(original.id());
        assertThat(updated.createdBy()).isEqualTo(original.createdBy());
        assertThat(updated.createdAt()).isEqualTo(original.createdAt());
        assertThat(updated.version()).isEqualTo(1);
        assertThat(updated.amount().amount()).isEqualByComparingTo("45");
        assertThat(updated.accountId()).isEqualTo(f.bank.id());
        assertThat(updated.note()).isEqualTo("Corregido");
        assertThat(s.transactions.all()).hasSize(1);
        assertThat(s.events.published()).as("editar uno ya confirmado no vuelve a publicar").isEmpty();
    }

    @Test
    void al_cambiar_a_otra_moneda_recalcula_el_tipo_de_cambio_y_el_monto_base() {
        Transaction original = f.register(f.expense("10"));
        Transaction updated = s.update.update(s.editor(), original.id(), f.withRate(f.expense(TransactionFixture.TODAY, "12", f.usd.id()), "3.74")).block();
        assertThat(updated.exchangeRate()).isEqualByComparingTo("3.74");
        assertThat(updated.amountBase()).isEqualByComparingTo("44.88");

        Transaction back = s.update.update(s.editor(), original.id(), f.expense("10")).block();
        assertThat(back.exchangeRate()).isNull();
        assertThat(back.amountBase()).isNull();
    }

    @Test
    void editar_pasa_por_las_mismas_reglas_que_registrar() {
        Transaction original = f.register(f.expense("10"));
        assertThat(Expect.thrown(BusinessRuleException.class, () -> s.update.update(s.editor(), original.id(), f.expense("0")).block()).code())
                .isEqualTo("AMOUNT_MUST_BE_POSITIVE");
        assertThat(Expect.thrown(BusinessRuleException.class, () -> s.update.update(s.editor(), original.id(), f.expense(TransactionFixture.TODAY, "10", f.usd.id())).block()).code())
                .isEqualTo("EXCHANGE_RATE_REQUIRED");
        assertThat(s.transactions.all().get(0).amount().amount()).isEqualByComparingTo("10");
    }

    @Test
    void un_pendiente_que_se_edita_a_confirmado_publica_el_evento_una_sola_vez() {
        Transaction planned = f.register(f.withStatus(f.expense("41.30"), "PLANNED"));
        assertThat(s.events.published()).isEmpty();

        Transaction posted = s.update.update(s.editor(), planned.id(), f.expense("40")).block();

        assertThat(posted.status()).isEqualTo(TransactionStatus.POSTED);
        assertThat(s.events.published()).hasSize(1);
        s.update.update(s.editor(), planned.id(), f.expense("39")).block();
        assertThat(s.events.published()).hasSize(1);
    }

    @Test
    void conserva_una_cuenta_archivada_despues_pero_rechaza_pasarse_a_otra_archivada() {
        Transaction original = f.register(f.expense("10"));
        s.usage.accountHasTransactions(f.cash.id());
        s.manageAccounts.delete(s.editor(), f.cash.id()).block();       // la cuenta del movimiento queda archivada
        Account archivedBank = s.createAccount(s.editor(), new AccountCommand("Vieja", "SAVINGS", null, "PEN", null, null, null, null, null));
        s.usage.accountHasTransactions(archivedBank.id());
        s.manageAccounts.delete(s.editor(), archivedBank.id()).block();

        // sigue editable sin cambiar de cuenta
        assertThat(s.update.update(s.editor(), original.id(), f.expense("12")).block().amount().amount()).isEqualByComparingTo("12");
        // pero no puede apuntar a otra archivada
        assertThat(Expect.thrown(ValidationException.class,
                () -> s.update.update(s.editor(), original.id(), f.expense(TransactionFixture.TODAY, "12", archivedBank.id())).block()).field()).isEqualTo("accountId");
    }

    @Test
    void editar_lo_que_no_existe_es_de_otro_espacio_o_sin_permiso() {
        Transaction original = f.register(f.expense("10"));
        assertThat(Expect.thrown(NotFoundException.class, () -> s.update.update(s.editor(), UUID.randomUUID(), f.expense("5")).block()).code()).isEqualTo("NOT_FOUND");
        assertThat(Expect.thrown(NotFoundException.class,
                () -> s.update.update(s.access(s.ws2, WorkspaceRole.OWNER), original.id(), f.expense("5")).block()).code()).isEqualTo("NOT_FOUND");
        assertThat(Expect.thrown(ForbiddenException.class, () -> s.update.update(s.viewer(), original.id(), f.expense("5")).block()).code()).isEqualTo("ROLE_INSUFFICIENT");
    }

    @Test
    void al_editar_se_guardan_el_proyecto_y_el_trabajo_indicados() {
        Transaction original = f.register(f.expense("10"));
        UUID project = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        TransactionCommand withProject = new TransactionCommand("EXPENSE", TransactionFixture.TODAY, new BigDecimal("10"), f.cash.id(), null, null, null, null,
                f.food.id(), null, project, item);

        Transaction updated = s.update.update(s.editor(), original.id(), withProject).block();

        assertThat(updated.projectId()).isEqualTo(project);
        assertThat(updated.projectItemId()).isEqualTo(item);
    }

    // ---- borrar ----

    @Test
    void borra_un_movimiento_que_deja_de_existir_para_consultas() {
        Transaction t = f.register(f.expense("10"));
        s.delete.delete(s.editor(), t.id()).block();

        assertThat(s.transactions.isDeleted(t.id())).isTrue();
        assertThat(Expect.thrown(NotFoundException.class, () -> s.transactionQuery.get(s.viewer(), t.id()).block()).code()).isEqualTo("NOT_FOUND");
        assertThat(Expect.thrown(NotFoundException.class, () -> s.delete.delete(s.editor(), t.id()).block()).code()).isEqualTo("NOT_FOUND");
        assertThat(Expect.thrown(NotFoundException.class, () -> s.update.update(s.editor(), t.id(), f.expense("5")).block()).code()).isEqualTo("NOT_FOUND");
    }

    @Test
    void borrar_exige_editor_y_un_movimiento_del_espacio() {
        Transaction t = f.register(f.expense("10"));
        assertThat(Expect.thrown(ForbiddenException.class, () -> s.delete.delete(s.viewer(), t.id()).block()).code()).isEqualTo("ROLE_INSUFFICIENT");
        assertThat(Expect.thrown(NotFoundException.class, () -> s.delete.delete(s.access(s.ws2, WorkspaceRole.OWNER), t.id()).block()).code()).isEqualTo("NOT_FOUND");
        assertThat(s.transactions.isDeleted(t.id())).isFalse();
    }

    // ---- confirmar ----

    @Test
    void confirma_un_pendiente_y_publica_el_evento() {
        Transaction planned = f.register(f.withStatus(f.expense(LocalDate.of(2026, 12, 4), "41.30", f.cash.id()), "PLANNED"));
        assertThat(s.events.published()).isEmpty();

        Transaction confirmed = s.confirm.confirm(s.editor(), planned.id()).block();

        assertThat(confirmed.status()).isEqualTo(TransactionStatus.POSTED);
        assertThat(confirmed.date()).isEqualTo(LocalDate.of(2026, 12, 4));
        assertThat(confirmed.version()).isEqualTo(1);
        assertThat(s.events.published()).hasSize(1);
        assertThat(s.transactions.all().get(0).status()).isEqualTo(TransactionStatus.POSTED);
    }

    @Test
    void confirmar_uno_con_fecha_futura_lo_cuenta_desde_hoy() {
        Transaction planned = f.register(f.withStatus(f.expense(LocalDate.of(2026, 12, 20), "41.30", f.cash.id()), "PLANNED"));
        assertThat(s.confirm.confirm(s.editor(), planned.id()).block().date()).isEqualTo(TransactionFixture.TODAY);
    }

    @Test
    void confirmar_lo_ya_confirmado_es_transaction_not_planned_y_no_publica() {
        Transaction posted = f.register(f.expense("10"));
        s.events.published().clear();
        assertThat(Expect.thrown(BusinessRuleException.class, () -> s.confirm.confirm(s.editor(), posted.id()).block()).code()).isEqualTo("TRANSACTION_NOT_PLANNED");
        assertThat(s.events.published()).isEmpty();
    }

    @Test
    void confirmar_exige_editor_y_un_movimiento_del_espacio() {
        Transaction planned = f.register(f.withStatus(f.expense("10"), "PLANNED"));
        assertThat(Expect.thrown(ForbiddenException.class, () -> s.confirm.confirm(s.viewer(), planned.id()).block()).code()).isEqualTo("ROLE_INSUFFICIENT");
        assertThat(Expect.thrown(NotFoundException.class, () -> s.confirm.confirm(s.access(s.ws2, WorkspaceRole.OWNER), planned.id()).block()).code()).isEqualTo("NOT_FOUND");
        assertThat(Expect.thrown(NotFoundException.class, () -> s.confirm.confirm(s.editor(), UUID.randomUUID()).block()).code()).isEqualTo("NOT_FOUND");
    }

    @Test
    void no_pisa_el_cambio_que_hizo_otra_persona_mientras_tanto() {
        Transaction original = f.register(f.expense("10"));
        s.update.update(s.editor(), original.id(), f.expense("20"), 0).block();
        assertThat(Expect.thrown(ConflictException.class, () -> s.update.update(s.editor(), original.id(), f.expense("30"), 0).block()).code())
                .isEqualTo("TRANSACTION_CHANGED");
        assertThat(s.transactions.all().get(0).amount().amount()).isEqualByComparingTo("20");
        s.update.update(s.editor(), original.id(), f.expense("30")).block();   // sin decir la versión, como antes
    }
}
