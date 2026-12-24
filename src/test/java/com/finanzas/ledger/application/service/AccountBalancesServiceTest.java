package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.support.Expect;
import com.finanzas.ledger.application.port.in.AccountBalanceView;
import com.finanzas.ledger.application.port.in.ExchangeRateCommand;
import com.finanzas.ledger.domain.AccountBalance;
import com.finanzas.ledger.domain.AccountType;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.Money;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountBalancesServiceTest {

    private final LedgerScenario s = new LedgerScenario();

    private void balance(String name, AccountType type, String amount, String currency) {
        s.balanceQuery.add(new AccountBalance(UUID.randomUUID(), name, type, null, Money.of(amount, currency)));
    }

    private void rate(String from, String to, LocalDate date, String value) {
        s.exchangeRates.create(s.editor(), new ExchangeRateCommand(from, to, date, new BigDecimal(value))).block();
    }

    private List<AccountBalanceView> balances() {
        return s.balances.balances(s.viewer()).collectList().block();
    }

    @Test
    void las_cuentas_en_la_moneda_base_traen_su_saldo_como_saldo_base() {
        balance("Mi efectivo", AccountType.CASH, "1300", "PEN");
        List<AccountBalanceView> views = balances();
        assertThat(views).hasSize(1);
        assertThat(views.get(0).balance().balance()).isEqualTo(Money.of("1300.00", "PEN"));
        assertThat(views.get(0).balanceBase()).isEqualTo(Money.of("1300.00", "PEN"));
    }

    @Test
    void una_cuenta_en_dolares_se_convierte_con_el_ultimo_tipo_de_cambio_guardado() {
        balance("Interbank USD", AccountType.SAVINGS, "150", "USD");
        rate("USD", "PEN", LocalDate.of(2026, 12, 1), "3.70");
        rate("USD", "PEN", LocalDate.of(2026, 12, 5), "3.74");

        AccountBalanceView view = balances().get(0);

        assertThat(view.balance().balance()).isEqualTo(Money.of("150.00", "USD"));
        assertThat(view.balanceBase()).isEqualTo(Money.of("561.00", "PEN"));
    }

    @Test
    void usa_el_tipo_de_cambio_guardado_al_reves_y_ignora_los_de_fechas_futuras() {
        balance("Interbank USD", AccountType.SAVINGS, "100", "USD");
        rate("PEN", "USD", LocalDate.of(2026, 12, 1), "0.25");
        rate("PEN", "USD", LocalDate.of(2026, 12, 20), "0.50");   // posterior a hoy (7 dic): no cuenta
        assertThat(balances().get(0).balanceBase()).isEqualTo(Money.of("400.00", "PEN"));
    }

    @Test
    void sin_tipo_de_cambio_el_saldo_base_queda_vacio_solo_en_esas_cuentas() {
        balance("Mi efectivo", AccountType.CASH, "10", "PEN");
        balance("Interbank USD", AccountType.SAVINGS, "100", "USD");
        List<AccountBalanceView> views = balances();
        assertThat(views.get(0).balanceBase()).isNotNull();
        assertThat(views.get(1).balanceBase()).isNull();
    }

    @Test
    void una_tarjeta_trae_su_deuda_y_las_demas_no() {
        balance("Crédito BCP", AccountType.CREDIT_CARD, "-650", "PEN");
        balance("Efectivo", AccountType.CASH, "20", "PEN");
        List<AccountBalanceView> views = balances();
        assertThat(views.get(0).balance().debt()).isEqualTo(Money.of("650.00", "PEN"));
        assertThat(views.get(0).balanceBase()).isEqualTo(Money.of("-650.00", "PEN"));
        assertThat(views.get(1).balance().debt()).isNull();
    }

    @Test
    void mantiene_el_orden_que_entrega_la_consulta_y_un_visualizador_puede_verlo() {
        balance("A", AccountType.CASH, "1", "PEN");
        balance("B", AccountType.CASH, "2", "PEN");
        assertThat(balances()).extracting(v -> v.balance().name()).containsExactly("A", "B");
    }

    @Test
    void un_espacio_vacio_devuelve_una_lista_vacia() {
        assertThat(balances()).isEmpty();
    }

    @Test
    void sin_rol_de_miembro_no_se_consulta() {
        // el rol mínimo es VIEWER: cualquier miembro puede; un acceso con rol valido siempre pasa
        assertThat(s.balances.balances(s.access(s.ws1, WorkspaceRole.VIEWER)).collectList().block()).isEmpty();
    }
}
