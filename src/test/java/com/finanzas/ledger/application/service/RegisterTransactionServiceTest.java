package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.support.Expect;
import com.finanzas.ledger.api.TransactionPostedEvent;
import com.finanzas.ledger.application.port.in.AccountCommand;
import com.finanzas.ledger.application.port.in.CategoryCommand;
import com.finanzas.ledger.application.port.in.ExchangeRateCommand;
import com.finanzas.ledger.application.port.in.TransactionCommand;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.domain.Category;
import com.finanzas.ledger.domain.Idempotency;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class RegisterTransactionServiceTest {

    private final TransactionFixture f = new TransactionFixture();
    private final LedgerScenario s = f.s;

    // ---- registro básico y evento ----

    @Test
    void registra_un_egreso_en_el_espacio_con_el_usuario_como_autor() {
        Transaction t = f.register(f.expense("31.10"));

        assertThat(t.workspaceId()).isEqualTo(s.ws1);
        assertThat(t.createdBy()).isEqualTo(s.editor().userId());
        assertThat(t.amount().amount()).isEqualByComparingTo("31.10");
        assertThat(t.status().name()).isEqualTo("POSTED");
        assertThat(s.transactions.all()).containsExactly(t);
    }

    @Test
    void al_registrar_un_movimiento_confirmado_publica_el_evento_con_sus_datos() {
        Transaction t = f.register(f.expense("31.10"));

        assertThat(s.events.published()).hasSize(1);
        TransactionPostedEvent event = (TransactionPostedEvent) s.events.published().get(0);
        assertThat(event.workspaceId()).isEqualTo(s.ws1);
        assertThat(event.transactionId()).isEqualTo(t.id());
        assertThat(event.type()).isEqualTo("EXPENSE");
        assertThat(event.amount()).isEqualByComparingTo("31.10");
        assertThat(event.currency()).isEqualTo("PEN");
        assertThat(event.accountId()).isEqualTo(f.cash.id());
        assertThat(event.categoryId()).isEqualTo(f.food.id());
        assertThat(event.createdBy()).isEqualTo(s.editor().userId());
    }

    @Test
    void un_movimiento_pendiente_no_publica_el_evento() {
        f.register(f.withStatus(f.expense("41.30"), "planned"));
        assertThat(s.events.published()).isEmpty();
    }

    @Test
    void si_el_oyente_del_evento_falla_el_movimiento_queda_registrado() {
        s.events.failWhenPublishing();
        Transaction t = f.register(f.expense("5"));
        assertThat(s.transactions.all()).containsExactly(t);
    }

    @Test
    void un_visualizador_no_puede_registrar() {
        ForbiddenException e = Expect.thrown(ForbiddenException.class, () -> s.register.register(s.viewer(), f.expense("5"), null).block());
        assertThat(e.code()).isEqualTo("ROLE_INSUFFICIENT");
        assertThat(s.transactions.all()).isEmpty();
        assertThat(s.events.published()).isEmpty();
    }

    @Test
    void la_fecha_de_hoy_sale_del_reloj_y_la_zona_horaria_del_espacio() {
        // 2026-12-08 03:00 UTC sigue siendo 7 dic en Lima (UTC-5): el 8 es futuro
        s.clock.advance(java.time.Duration.ofHours(12));
        assertThat(Expect.thrown(ValidationException.class, () -> f.register(f.expense(LocalDate.of(2026, 12, 8), "5", f.cash.id()))).field()).isEqualTo("date");
        assertThat(f.register(f.expense(LocalDate.of(2026, 12, 7), "5", f.cash.id()))).isNotNull();
        // pasadas las 05:00 UTC del día 8 ya es 8 dic en Lima
        s.clock.advance(java.time.Duration.ofHours(3));
        assertThat(f.register(f.expense(LocalDate.of(2026, 12, 8), "5", f.cash.id()))).isNotNull();
    }

    // ---- cuentas y categorías del espacio ----

    @Test
    void una_cuenta_o_categoria_de_otro_espacio_no_existe() {
        var other = s.access(s.ws2, WorkspaceRole.OWNER);
        Account foreign = s.createAccount(other, s.cash("Ajena"));
        Category foreignCat = s.manageCategories.create(other, new CategoryCommand("Ajena", "EXPENSE", null)).block();

        ValidationException account = Expect.thrown(ValidationException.class, () -> f.register(f.expense(TransactionFixture.TODAY, "5", foreign.id())));
        assertThat(account.field()).isEqualTo("accountId");
        TransactionCommand withForeignCategory = new TransactionCommand("EXPENSE", TransactionFixture.TODAY, new BigDecimal("5"), f.cash.id(), null, null, null,
                null, foreignCat.id(), null, null, null);
        assertThat(Expect.thrown(ValidationException.class, () -> f.register(withForeignCategory)).field()).isEqualTo("categoryId");
        assertThat(s.transactions.all()).isEmpty();
    }

    @Test
    void no_se_registra_en_cuentas_ni_categorias_archivadas() {
        s.usage.accountHasTransactions(f.cash.id());
        s.manageAccounts.delete(s.editor(), f.cash.id()).block();   // con movimientos: queda archivada
        assertThat(Expect.thrown(ValidationException.class, () -> f.register(f.expense("5"))).field()).isEqualTo("accountId");

        s.usage.categoryHasTransactions(f.food.id());
        s.manageCategories.delete(s.editor(), f.food.id()).block();
        TransactionCommand toBank = new TransactionCommand("EXPENSE", TransactionFixture.TODAY, new BigDecimal("5"), f.bank.id(), null, null, null, null, f.food.id(), null, null, null);
        assertThat(Expect.thrown(ValidationException.class, () -> f.register(toBank)).field()).isEqualTo("categoryId");
    }

    @Test
    void datos_obligatorios_y_tipos_invalidos_son_validation_error() {
        TransactionCommand base = f.expense("5");
        assertThat(Expect.thrown(ValidationException.class, () -> f.register(new TransactionCommand(null, base.date(), base.amount(), base.accountId(), null,
                null, null, null, base.categoryId(), null, null, null))).field()).isEqualTo("type");
        assertThat(Expect.thrown(ValidationException.class, () -> f.register(new TransactionCommand("OTRO", base.date(), base.amount(), base.accountId(), null,
                null, null, null, base.categoryId(), null, null, null))).field()).isEqualTo("type");
        assertThat(Expect.thrown(ValidationException.class, () -> f.register(f.withStatus(base, "HECHO"))).field()).isEqualTo("status");
        assertThat(Expect.thrown(ValidationException.class, () -> f.register(new TransactionCommand("EXPENSE", null, base.amount(), base.accountId(), null,
                null, null, null, base.categoryId(), null, null, null))).field()).isEqualTo("date");
        assertThat(Expect.thrown(ValidationException.class, () -> f.register(new TransactionCommand("EXPENSE", base.date(), base.amount(), null, null,
                null, null, null, base.categoryId(), null, null, null))).field()).isEqualTo("accountId");
        assertThat(Expect.thrown(BusinessRuleException.class, () -> f.register(f.expense("0"))).code()).isEqualTo("AMOUNT_MUST_BE_POSITIVE");
        assertThat(s.transactions.all()).isEmpty();
    }

    // ---- tipo de cambio ----

    private void saveRate(String from, String to, LocalDate date, String rate) {
        s.exchangeRates.create(s.editor(), new ExchangeRateCommand(from, to, date, new BigDecimal(rate))).block();
    }

    @Test
    void una_cuenta_en_dolares_usa_el_tipo_de_cambio_indicado() {
        Transaction t = f.register(f.withRate(f.expense(TransactionFixture.TODAY, "12", f.usd.id()), "3.74"));
        assertThat(t.exchangeRate()).isEqualByComparingTo("3.74");
        assertThat(t.amountBase()).isEqualByComparingTo("44.88");
        assertThat(t.amount().currency().getCurrencyCode()).isEqualTo("USD");
    }

    @Test
    void sin_tipo_de_cambio_usa_el_ultimo_guardado_hasta_la_fecha_del_movimiento() {
        saveRate("USD", "PEN", LocalDate.of(2026, 12, 1), "3.70");
        saveRate("USD", "PEN", LocalDate.of(2026, 12, 5), "3.74");
        saveRate("USD", "PEN", LocalDate.of(2026, 12, 7), "3.90");

        assertThat(f.register(f.expense(LocalDate.of(2026, 12, 6), "10", f.usd.id())).exchangeRate()).isEqualByComparingTo("3.74");
        assertThat(f.register(f.expense(LocalDate.of(2026, 12, 2), "10", f.usd.id())).exchangeRate()).isEqualByComparingTo("3.70");
        assertThat(f.register(f.expense(TransactionFixture.TODAY, "10", f.usd.id())).amountBase()).isEqualByComparingTo("39.00");
    }

    @Test
    void usa_un_tipo_de_cambio_guardado_al_reves_invirtiendolo() {
        saveRate("PEN", "USD", LocalDate.of(2026, 12, 1), "0.25");
        Transaction t = f.register(f.expense(LocalDate.of(2026, 12, 2), "10", f.usd.id()));
        assertThat(t.exchangeRate()).isEqualByComparingTo("4");
        assertThat(t.amountBase()).isEqualByComparingTo("40.00");
    }

    @Test
    void sin_ningun_tipo_de_cambio_anterior_es_exchange_rate_required() {
        saveRate("USD", "PEN", LocalDate.of(2026, 12, 6), "3.74");   // posterior a la fecha del movimiento: no sirve
        BusinessRuleException e = Expect.thrown(BusinessRuleException.class,
                () -> f.register(f.expense(LocalDate.of(2026, 12, 2), "10", f.usd.id())));
        assertThat(e.code()).isEqualTo("EXCHANGE_RATE_REQUIRED");
        assertThat(s.transactions.all()).isEmpty();
    }

    @Test
    void en_el_espacio_en_dolares_una_cuenta_en_soles_es_la_extranjera() {
        var other = s.access(s.ws2, WorkspaceRole.EDITOR);
        Account soles = s.createAccount(other, new AccountCommand("Soles", "CASH", null, "PEN", null, null, null, null, null));
        Category cat = s.manageCategories.create(other, new CategoryCommand("Gastos", "EXPENSE", null)).block();
        TransactionCommand c = new TransactionCommand("EXPENSE", TransactionFixture.TODAY, new BigDecimal("374"), soles.id(), null, null, null, new BigDecimal("0.2674"), cat.id(), null, null, null);

        Transaction t = s.register.register(other, c, null).block();

        assertThat(t.exchangeRate()).isEqualByComparingTo("0.2674");
        assertThat(t.amountBase()).isEqualByComparingTo("100.01");   // 374 x 0.2674 = 100.0076 -> 100.01
    }

    // ---- transferencias ----

    @Test
    void registra_una_transferencia_y_publica_el_evento_con_origen_y_destino() {
        Transaction t = f.register(f.transfer("300", f.bank.id(), f.cash.id(), null));
        assertThat(t.toAccountId()).isEqualTo(f.cash.id());
        assertThat(t.categoryId()).isNull();
        TransactionPostedEvent event = (TransactionPostedEvent) s.events.published().get(0);
        assertThat(event.type()).isEqualTo("TRANSFER");
        assertThat(event.toAccountId()).isEqualTo(f.cash.id());
    }

    @Test
    void transferencia_entre_monedas_exige_monto_de_destino() {
        assertThat(Expect.thrown(BusinessRuleException.class, () -> f.register(f.transfer("374", f.bank.id(), f.usd.id(), null))).code())
                .isEqualTo("TO_AMOUNT_REQUIRED");
        Transaction t = f.register(f.transfer("374", f.bank.id(), f.usd.id(), "100"));
        assertThat(t.toAmount().amount()).isEqualByComparingTo("100");
        assertThat(t.toAmount().currency().getCurrencyCode()).isEqualTo("USD");
    }

    @Test
    void transferencia_a_la_misma_cuenta_o_a_una_ajena_o_con_categoria_se_rechaza() {
        assertThat(Expect.thrown(BusinessRuleException.class, () -> f.register(f.transfer("5", f.cash.id(), f.cash.id(), null))).code())
                .isEqualTo("TRANSFER_SAME_ACCOUNT");
        Account foreign = s.createAccount(s.access(s.ws2, WorkspaceRole.OWNER), s.cash("Ajena"));
        assertThat(Expect.thrown(ValidationException.class, () -> f.register(f.transfer("5", f.cash.id(), foreign.id(), null))).field()).isEqualTo("toAccountId");
        TransactionCommand withCategory = new TransactionCommand("TRANSFER", TransactionFixture.TODAY, new BigDecimal("5"), f.cash.id(), null, f.bank.id(), null, null, f.food.id(), null, null, null);
        assertThat(Expect.thrown(ValidationException.class, () -> f.register(withCategory)).field()).isEqualTo("categoryId");
    }

    // ---- idempotencia ----

    @Test
    void un_reintento_con_la_misma_clave_y_cuerpo_devuelve_el_original_sin_duplicar_ni_publicar_otra_vez() {
        Transaction first = s.register.register(s.editor(), f.expense("36"), "clave-1").block();
        Transaction retry = s.register.register(s.editor(), f.expense("36"), "clave-1").block();

        assertThat(retry.id()).isEqualTo(first.id());
        assertThat(s.transactions.all()).hasSize(1);
        assertThat(s.events.published()).hasSize(1);
    }

    @Test
    void cuerpos_equivalentes_con_distinto_formato_son_el_mismo_reintento() {
        TransactionCommand a = new TransactionCommand("expense", TransactionFixture.TODAY, new BigDecimal("36"), f.cash.id(), null, null, null, null, f.food.id(), "  Pack ", null, null);
        TransactionCommand b = new TransactionCommand("EXPENSE", TransactionFixture.TODAY, new BigDecimal("36.00"), f.cash.id(), "POSTED", null, null, null, f.food.id(), "Pack", null, null);
        Transaction first = s.register.register(s.editor(), a, "clave-2").block();
        assertThat(s.register.register(s.editor(), b, "clave-2").block().id()).isEqualTo(first.id());
    }

    @Test
    void la_misma_clave_con_otro_cuerpo_es_idempotency_key_reused() {
        s.register.register(s.editor(), f.expense("36"), "clave-3").block();
        ConflictException e = Expect.thrown(ConflictException.class, () -> s.register.register(s.editor(), f.expense("37"), "clave-3").block());
        assertThat(e.code()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        assertThat(s.transactions.all()).hasSize(1);
    }

    @Test
    void la_clave_es_por_espacio() {
        s.register.register(s.editor(), f.expense("36"), "clave-4").block();
        var other = s.access(s.ws2, WorkspaceRole.EDITOR);
        Account acc = s.createAccount(other, s.cash("Caja"));
        Category cat = s.manageCategories.create(other, new CategoryCommand("Gastos", "EXPENSE", null)).block();
        Transaction second = s.register.register(other, new TransactionCommand("EXPENSE", TransactionFixture.TODAY, new BigDecimal("36"), acc.id(), null, null, null,
                new BigDecimal("1"), cat.id(), null, null, null), "clave-4").block();
        assertThat(second.workspaceId()).isEqualTo(s.ws2);
        assertThat(s.transactions.all()).hasSize(2);
    }

    @Test
    void la_clave_de_un_movimiento_borrado_sigue_consumida() {
        Transaction first = s.register.register(s.editor(), f.expense("36"), "clave-5").block();
        s.delete.delete(s.editor(), first.id()).block();
        // el reintento devuelve el original (ya borrado): no se crea otro movimiento
        assertThat(s.register.register(s.editor(), f.expense("36"), "clave-5").block().id()).isEqualTo(first.id());
        assertThat(s.transactions.all()).hasSize(1);
    }

    @Test
    void una_clave_demasiado_larga_es_validation_error_y_una_vacia_se_ignora() {
        assertThat(Expect.thrown(ValidationException.class, () -> s.register.register(s.editor(), f.expense("5"), "k".repeat(101)).block()).field())
                .isEqualTo("Idempotency-Key");
        s.register.register(s.editor(), f.expense("5"), "  ").block();
        s.register.register(s.editor(), f.expense("5"), null).block();
        assertThat(s.transactions.all()).hasSize(2);
    }

    private Transaction winner(String amount, String hash) {
        Transaction t = Transaction.register(TransactionFixtureDrafts.expense(f, amount), s.ws1, s.editor().userId(),
                s.clock.instant(), TransactionFixture.TODAY, java.util.Currency.getInstance("PEN"), new Idempotency("clave-carrera", hash));
        return t;
    }

    @Test
    void dos_peticiones_iguales_a_la_vez_la_perdedora_recibe_el_movimiento_de_la_ganadora() {
        Transaction winner = winner("36", RequestFingerprint.of(f.expense("36")));
        s.transactions.raceWith(winner);

        Transaction result = s.register.register(s.editor(), f.expense("36"), "clave-carrera").block();

        assertThat(result.id()).isEqualTo(winner.id());
        assertThat(s.transactions.all()).containsExactly(winner);
    }

    @Test
    void en_una_carrera_con_otro_cuerpo_es_idempotency_key_reused() {
        s.transactions.raceWith(winner("99", RequestFingerprint.of(f.expense("99"))));
        ConflictException e = Expect.thrown(ConflictException.class, () -> s.register.register(s.editor(), f.expense("36"), "clave-carrera").block());
        assertThat(e.code()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
    }

    // ---- claves foráneas de proyecto ----

    @Test
    void un_proyecto_o_trabajo_inexistente_se_traduce_a_validation_error_del_campo() {
        s.transactions.failNextSaveWith(new DataIntegrityViolationException("insert or update on table \"transactions\" violates foreign key constraint \"fk_tx_project\""));
        assertThat(Expect.thrown(ValidationException.class, () -> f.register(f.expense("5"))).field()).isEqualTo("projectId");

        s.transactions.failNextSaveWith(new DataIntegrityViolationException("... violates foreign key constraint \"fk_tx_project_item\""));
        assertThat(Expect.thrown(ValidationException.class, () -> f.register(f.expense("5"))).field()).isEqualTo("projectItemId");
    }

    @Test
    void otra_violacion_de_integridad_no_se_disfraza() {
        s.transactions.failNextSaveWith(new DataIntegrityViolationException("algo raro"));
        Expect.thrown(DataIntegrityViolationException.class, () -> f.register(f.expense("5")));
    }
}
