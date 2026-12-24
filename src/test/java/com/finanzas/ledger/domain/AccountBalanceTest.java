package com.finanzas.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.shared.domain.Money;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountBalanceTest {

    private static AccountBalance balance(AccountType type, String amount) {
        return new AccountBalance(UUID.randomUUID(), "X", type, null, Money.of(amount, "PEN"));
    }

    @Test
    void la_deuda_de_una_tarjeta_es_su_saldo_negativo_en_positivo() {
        assertThat(balance(AccountType.CREDIT_CARD, "-650").debt()).isEqualTo(Money.of("650.00", "PEN"));
    }

    @Test
    void una_tarjeta_sin_deuda_o_a_favor_debe_cero() {
        assertThat(balance(AccountType.CREDIT_CARD, "0").debt()).isEqualTo(Money.of("0.00", "PEN"));
        assertThat(balance(AccountType.CREDIT_CARD, "120").debt()).isEqualTo(Money.of("0.00", "PEN"));
    }

    @Test
    void las_demas_cuentas_no_tienen_deuda() {
        assertThat(balance(AccountType.CASH, "-5").debt()).isNull();
        assertThat(balance(AccountType.SAVINGS, "100").debt()).isNull();
    }
}
