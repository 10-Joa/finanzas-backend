package com.finanzas.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CardStatementTest {

    private static final WorkspaceId WS = new WorkspaceId(UUID.randomUUID());
    private static final StatementPeriod DEC = StatementPeriod.parse("2026-12");
    private static final LocalDate CLOSING = LocalDate.of(2026, 12, 20);
    private static final LocalDate DUE = LocalDate.of(2027, 1, 15);

    private final Account card = Account.create(WS, "Crédito BCP", AccountType.CREDIT_CARD, null, Money.of("0", "PEN"), null, 20, 15, null);

    @Test
    void arma_el_estado_con_los_montos_en_la_moneda_de_la_tarjeta() {
        CardStatement s = CardStatement.of(card, DEC, CLOSING, DUE, new BigDecimal("850"), new BigDecimal("120"), null);
        assertThat(s.accountId()).isEqualTo(card.id());
        assertThat(s.statementAmount()).isEqualTo(Money.of("850.00", "PEN"));
        assertThat(s.minimumPayment()).isEqualTo(Money.of("120.00", "PEN"));
        assertThat(s.paidAt()).isNull();
    }

    @Test
    void los_montos_son_opcionales() {
        CardStatement s = CardStatement.of(card, DEC, CLOSING, DUE, null, null, null);
        assertThat(s.statementAmount()).isNull();
        assertThat(s.minimumPayment()).isNull();
    }

    @Test
    void solo_las_tarjetas_de_credito_tienen_estados() {
        Account cash = Account.create(WS, "Efectivo", AccountType.CASH, null, Money.of("0", "PEN"), null, null, null, null);
        assertThat(Expect.thrown(BusinessRuleException.class, () -> CardStatement.of(cash, DEC, CLOSING, DUE, null, null, null)).code())
                .isEqualTo("NOT_A_CREDIT_CARD");
    }

    @Test
    void el_pago_no_puede_ser_anterior_al_corte() {
        assertThat(Expect.thrown(ValidationException.class,
                () -> CardStatement.of(card, DEC, CLOSING, LocalDate.of(2026, 12, 15), null, null, null)).field()).isEqualTo("dueDate");
        assertThat(CardStatement.of(card, DEC, CLOSING, CLOSING, null, null, null).dueDate()).isEqualTo(CLOSING);
    }

    @Test
    void las_fechas_son_obligatorias_y_los_montos_no_negativos() {
        assertThat(Expect.thrown(ValidationException.class, () -> CardStatement.of(card, DEC, null, DUE, null, null, null)).field()).isEqualTo("closingDate");
        assertThat(Expect.thrown(ValidationException.class, () -> CardStatement.of(card, DEC, CLOSING, null, null, null, null)).field()).isEqualTo("dueDate");
        assertThat(Expect.thrown(ValidationException.class, () -> CardStatement.of(card, DEC, CLOSING, DUE, new BigDecimal("-1"), null, null)).field())
                .isEqualTo("statementAmount");
        assertThat(Expect.thrown(ValidationException.class, () -> CardStatement.of(card, DEC, CLOSING, DUE, null, new BigDecimal("-0.01"), null)).field())
                .isEqualTo("minimumPayment");
    }
}
