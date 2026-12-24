package com.finanzas.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TransactionTest {

    private static final WorkspaceId WS = new WorkspaceId(UUID.randomUUID());
    private static final UserId USER = new UserId(UUID.randomUUID());
    private static final Currency PEN = Currency.getInstance("PEN");
    private static final Instant NOW = Instant.parse("2026-12-07T15:00:00.123456789Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 7);

    private final Account cash = account("Mi efectivo", AccountType.CASH, "PEN");
    private final Account bank = account("Interbank", AccountType.SAVINGS, "PEN");
    private final Account usd = account("Interbank USD", AccountType.SAVINGS, "USD");
    private final Category food = Category.create(WS, "Comida", CategoryKind.EXPENSE, null);
    private final Category salary = Category.create(WS, "Sueldo", CategoryKind.INCOME, null);

    private static Account account(String name, AccountType type, String currency) {
        return Account.create(WS, name, type, null, Money.of("0", currency), null, null, null, null);
    }

    private static BigDecimal n(String v) {
        return new BigDecimal(v);
    }

    private TransactionDraft expense(String amount) {
        return new TransactionDraft(TransactionType.EXPENSE, TransactionStatus.POSTED, TODAY, n(amount), cash, null, null, null,
                food, null, null, null);
    }

    private Transaction register(TransactionDraft draft) {
        return Transaction.register(draft, WS, USER, NOW, TODAY, PEN, null);
    }

    private TransactionDraft transfer(Account from, Account to, String amount, String toAmount) {
        return new TransactionDraft(TransactionType.TRANSFER, TransactionStatus.POSTED, TODAY, n(amount), from, to,
                toAmount == null ? null : n(toAmount), null, null, null, null, null);
    }

    @Test
    void ni_el_equivalente_ni_la_fecha_se_salen_de_lo_que_se_puede_guardar() {
        TransactionDraft huge = new TransactionDraft(TransactionType.EXPENSE, TransactionStatus.POSTED, TODAY, n("999999999999"), usd, null, null, n("3.7"),
                food, null, null, null);
        assertThat(Expect.thrown(ValidationException.class, () -> register(huge)).field()).isEqualTo("amount");
        for (LocalDate date : new LocalDate[] {LocalDate.of(1899, 12, 31), LocalDate.of(2201, 1, 1), LocalDate.MAX}) {
            TransactionDraft odd = new TransactionDraft(TransactionType.EXPENSE, TransactionStatus.PLANNED, date, n("1"), cash, null, null, null,
                    food, null, null, null);
            assertThat(Expect.thrown(ValidationException.class, () -> register(odd)).field()).isEqualTo("date");
        }
    }

    // ---- registro básico ----

    @Test
    void un_egreso_en_la_moneda_base_no_lleva_tipo_de_cambio() {
        Transaction t = register(expense("31.10"));

        assertThat(t.type()).isEqualTo(TransactionType.EXPENSE);
        assertThat(t.status()).isEqualTo(TransactionStatus.POSTED);
        assertThat(t.amount()).isEqualTo(Money.of("31.10", "PEN"));
        assertThat(t.accountId()).isEqualTo(cash.id());
        assertThat(t.categoryId()).isEqualTo(food.id());
        assertThat(t.exchangeRate()).isNull();
        assertThat(t.amountBase()).isNull();
        assertThat(t.toAccountId()).isNull();
        assertThat(t.version()).isZero();
        assertThat(t.createdBy()).isEqualTo(USER);
    }

    @Test
    void la_fecha_de_creacion_se_trunca_a_microsegundos_como_la_base() {
        assertThat(register(expense("1")).createdAt()).isEqualTo(Instant.parse("2026-12-07T15:00:00.123456Z"));
    }

    @Test
    void el_monto_debe_ser_mayor_que_cero() {
        for (String bad : new String[] {"0", "-5", "0.001"}) {
            assertThat(Expect.thrown(BusinessRuleException.class, () -> register(expense(bad))).code())
                    .as(bad).isEqualTo("AMOUNT_MUST_BE_POSITIVE");
        }
        assertThat(Expect.thrown(ValidationException.class, () -> register(expense("1000000000000"))).field()).isEqualTo("amount");
    }

    @Test
    void la_nota_se_limpia_y_admite_hasta_500_caracteres() {
        TransactionDraft d = expense("1");
        assertThat(register(new TransactionDraft(d.type(), d.status(), d.date(), d.amount(), cash, null, null, null, food, "  Mercado ", null, null)).note())
                .isEqualTo("Mercado");
        assertThat(register(new TransactionDraft(d.type(), d.status(), d.date(), d.amount(), cash, null, null, null, food, "   ", null, null)).note()).isNull();
        assertThat(Expect.thrown(ValidationException.class,
                () -> register(new TransactionDraft(d.type(), d.status(), d.date(), d.amount(), cash, null, null, null, food, "x".repeat(501), null, null))).field())
                .isEqualTo("note");
    }

    @Test
    void el_trabajo_de_un_proyecto_exige_el_proyecto() {
        TransactionDraft d = expense("1");
        assertThat(Expect.thrown(ValidationException.class, () -> register(new TransactionDraft(d.type(), d.status(), d.date(), d.amount(),
                cash, null, null, null, food, null, null, UUID.randomUUID()))).field()).isEqualTo("projectItemId");
        UUID project = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        Transaction t = register(new TransactionDraft(d.type(), d.status(), d.date(), d.amount(), cash, null, null, null, food, null, project, item));
        assertThat(t.projectId()).isEqualTo(project);
        assertThat(t.projectItemId()).isEqualTo(item);
    }

    // ---- fechas y estado ----

    @Test
    void un_movimiento_ya_realizado_no_puede_tener_fecha_futura_pero_uno_pendiente_si() {
        TransactionDraft d = expense("1");
        LocalDate tomorrow = TODAY.plusDays(1);
        assertThat(Expect.thrown(ValidationException.class, () -> register(new TransactionDraft(d.type(), TransactionStatus.POSTED, tomorrow,
                d.amount(), cash, null, null, null, food, null, null, null))).field()).isEqualTo("date");
        assertThat(register(new TransactionDraft(d.type(), TransactionStatus.PLANNED, tomorrow, d.amount(), cash, null, null, null, food, null, null, null))
                .date()).isEqualTo(tomorrow);
        assertThat(register(new TransactionDraft(d.type(), null, TODAY, d.amount(), cash, null, null, null, food, null, null, null)).status())
                .isEqualTo(TransactionStatus.POSTED);
    }

    // ---- ingresos, egresos y categoría ----

    @Test
    void ingresos_y_egresos_exigen_una_categoria_del_tipo_correcto() {
        TransactionDraft e = expense("1");
        assertThat(Expect.thrown(ValidationException.class, () -> register(new TransactionDraft(e.type(), e.status(), e.date(), e.amount(), cash,
                null, null, null, null, null, null, null))).field()).isEqualTo("categoryId");
        assertThat(Expect.thrown(BusinessRuleException.class, () -> register(new TransactionDraft(TransactionType.INCOME, e.status(), e.date(),
                e.amount(), cash, null, null, null, food, null, null, null))).code()).isEqualTo("CATEGORY_KIND_MISMATCH");
        assertThat(register(new TransactionDraft(TransactionType.INCOME, e.status(), e.date(), e.amount(), cash, null, null, null, salary, null, null, null))
                .categoryId()).isEqualTo(salary.id());
    }

    @Test
    void un_ingreso_o_egreso_no_lleva_destino_ni_monto_de_destino() {
        TransactionDraft e = expense("1");
        assertThat(Expect.thrown(ValidationException.class, () -> register(new TransactionDraft(e.type(), e.status(), e.date(), e.amount(), cash,
                bank, null, null, food, null, null, null))).field()).isEqualTo("toAccountId");
        assertThat(Expect.thrown(ValidationException.class, () -> register(new TransactionDraft(e.type(), e.status(), e.date(), e.amount(), cash,
                null, n("5"), null, food, null, null, null))).field()).isEqualTo("toAmount");
    }

    // ---- moneda extranjera ----

    @Test
    void una_cuenta_en_otra_moneda_exige_tipo_de_cambio_y_guarda_la_foto_del_cambio() {
        TransactionDraft d = new TransactionDraft(TransactionType.EXPENSE, TransactionStatus.POSTED, TODAY, n("12"), usd, null, null, null, food, null, null, null);
        assertThat(Expect.thrown(BusinessRuleException.class, () -> register(d)).code()).isEqualTo("EXCHANGE_RATE_REQUIRED");

        Transaction t = register(new TransactionDraft(d.type(), d.status(), d.date(), d.amount(), usd, null, null, n("3.74"), food, null, null, null));
        assertThat(t.amount()).isEqualTo(Money.of("12.00", "USD"));
        assertThat(t.exchangeRate()).isEqualByComparingTo("3.74");
        assertThat(t.exchangeRate().scale()).isEqualTo(8);
        assertThat(t.amountBase()).isEqualByComparingTo("44.88");
    }

    @Test
    void el_monto_base_se_redondea_una_sola_vez_al_final() {
        TransactionDraft d = new TransactionDraft(TransactionType.EXPENSE, TransactionStatus.POSTED, TODAY, n("0.01"), usd, null, null, n("3.745"), food, null, null, null);
        assertThat(register(d).amountBase()).isEqualByComparingTo("0.04");   // 0.01 x 3.745 = 0.03745
    }

    @Test
    void el_tipo_de_cambio_debe_ser_positivo_y_razonable() {
        for (String bad : new String[] {"0", "-3", "99999999999", "0.000000001"}) {
            assertThat(Expect.thrown(ValidationException.class, () -> register(new TransactionDraft(TransactionType.EXPENSE, TransactionStatus.POSTED, TODAY,
                    n("12"), usd, null, null, n(bad), food, null, null, null))).field()).as(bad).isEqualTo("exchangeRate");
        }
    }

    @Test
    void una_cuenta_en_la_moneda_base_ignora_el_tipo_de_cambio_que_llegue() {
        TransactionDraft e = expense("10");
        Transaction t = register(new TransactionDraft(e.type(), e.status(), e.date(), e.amount(), cash, null, null, n("3.74"), food, null, null, null));
        assertThat(t.exchangeRate()).isNull();
        assertThat(t.amountBase()).isNull();
    }

    // ---- transferencias ----

    @Test
    void una_transferencia_en_la_misma_moneda_no_lleva_monto_de_destino_aunque_llegue() {
        Transaction t = register(transfer(cash, bank, "300", "999"));
        assertThat(t.type()).isEqualTo(TransactionType.TRANSFER);
        assertThat(t.toAccountId()).isEqualTo(bank.id());
        assertThat(t.toAmount()).isNull();
        assertThat(t.categoryId()).isNull();
    }

    @Test
    void entre_monedas_distintas_exige_el_monto_que_entra_en_la_moneda_del_destino() {
        assertThat(Expect.thrown(BusinessRuleException.class, () -> register(transfer(cash, usd, "374", null))).code()).isEqualTo("TO_AMOUNT_REQUIRED");
        Transaction t = register(transfer(cash, usd, "374", "100"));
        assertThat(t.toAmount()).isEqualTo(Money.of("100.00", "USD"));
        assertThat(t.amount()).isEqualTo(Money.of("374.00", "PEN"));
        assertThat(Expect.thrown(BusinessRuleException.class, () -> register(transfer(cash, usd, "374", "0"))).code()).isEqualTo("AMOUNT_MUST_BE_POSITIVE");
    }

    @Test
    void desde_una_cuenta_extranjera_la_transferencia_tambien_guarda_el_cambio_a_moneda_base() {
        TransactionDraft d = transfer(usd, cash, "100", "374");
        Transaction t = register(new TransactionDraft(d.type(), d.status(), d.date(), d.amount(), usd, cash, d.toAmount(), n("3.74"), null, null, null, null));
        assertThat(t.exchangeRate()).isEqualByComparingTo("3.74");
        assertThat(t.amountBase()).isEqualByComparingTo("374.00");
    }

    @Test
    void reglas_de_la_transferencia_origen_distinto_destino_obligatorio_y_sin_categoria() {
        assertThat(Expect.thrown(BusinessRuleException.class, () -> register(transfer(cash, cash, "5", null))).code()).isEqualTo("TRANSFER_SAME_ACCOUNT");
        assertThat(Expect.thrown(ValidationException.class, () -> register(transfer(cash, null, "5", null))).field()).isEqualTo("toAccountId");
        TransactionDraft d = transfer(cash, bank, "5", null);
        assertThat(Expect.thrown(ValidationException.class, () -> register(new TransactionDraft(d.type(), d.status(), d.date(), d.amount(), cash, bank,
                null, null, food, null, null, null))).field()).isEqualTo("categoryId");
    }

    // ---- editar y confirmar ----

    @Test
    void revisar_conserva_identidad_autor_creacion_e_idempotencia_y_sube_la_version() {
        Idempotency idem = new Idempotency("k-1", "hash");
        Transaction original = Transaction.register(expense("10"), WS, USER, NOW, TODAY, PEN, idem);

        Transaction revised = original.revise(new TransactionDraft(TransactionType.EXPENSE, TransactionStatus.POSTED, TODAY.minusDays(1), n("25"),
                bank, null, null, null, food, "Corregido", null, null), TODAY, PEN);

        assertThat(revised.id()).isEqualTo(original.id());
        assertThat(revised.createdBy()).isEqualTo(USER);
        assertThat(revised.createdAt()).isEqualTo(original.createdAt());
        assertThat(revised.idempotency()).isEqualTo(idem);
        assertThat(revised.version()).isEqualTo(1);
        assertThat(revised.amount()).isEqualTo(Money.of("25.00", "PEN"));
        assertThat(revised.accountId()).isEqualTo(bank.id());
        assertThat(revised.date()).isEqualTo(TODAY.minusDays(1));
        assertThat(revised.note()).isEqualTo("Corregido");
        assertThat(original.amount()).isEqualTo(Money.of("10.00", "PEN"));
    }

    @Test
    void revisar_vuelve_a_pasar_por_todas_las_reglas() {
        Transaction original = register(expense("10"));
        assertThat(Expect.thrown(BusinessRuleException.class, () -> original.revise(expense("0"), TODAY, PEN)).code()).isEqualTo("AMOUNT_MUST_BE_POSITIVE");
        // pasar a otra moneda recalcula el cambio (aquí falta el tipo de cambio)
        TransactionDraft toUsd = new TransactionDraft(TransactionType.EXPENSE, TransactionStatus.POSTED, TODAY, n("10"), usd, null, null, null, food, null, null, null);
        assertThat(Expect.thrown(BusinessRuleException.class, () -> original.revise(toUsd, TODAY, PEN)).code()).isEqualTo("EXCHANGE_RATE_REQUIRED");
    }

    @Test
    void confirmar_pasa_un_pendiente_a_confirmado_conservando_su_fecha_si_ya_paso() {
        TransactionDraft d = expense("41.30");
        Transaction planned = register(new TransactionDraft(d.type(), TransactionStatus.PLANNED, TODAY.minusDays(3), d.amount(), cash, null, null, null, food, null, null, null));

        Transaction confirmed = planned.confirm(TODAY);

        assertThat(confirmed.status()).isEqualTo(TransactionStatus.POSTED);
        assertThat(confirmed.isPosted()).isTrue();
        assertThat(confirmed.date()).isEqualTo(TODAY.minusDays(3));
        assertThat(confirmed.version()).isEqualTo(1);
        assertThat(confirmed.id()).isEqualTo(planned.id());
    }

    @Test
    void confirmar_un_pendiente_con_fecha_futura_lo_cuenta_desde_hoy() {
        TransactionDraft d = expense("41.30");
        Transaction planned = register(new TransactionDraft(d.type(), TransactionStatus.PLANNED, TODAY.plusDays(8), d.amount(), cash, null, null, null, food, null, null, null));
        assertThat(planned.confirm(TODAY).date()).isEqualTo(TODAY);
    }

    @Test
    void solo_se_confirma_lo_pendiente() {
        Transaction posted = register(expense("5"));
        assertThat(Expect.thrown(BusinessRuleException.class, () -> posted.confirm(TODAY)).code()).isEqualTo("TRANSACTION_NOT_PLANNED");
    }
}
