package com.finanzas.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountTest {

    private static final WorkspaceId WS = new WorkspaceId(UUID.randomUUID());

    private static Money pen(String amount) {
        return Money.of(amount, "PEN");
    }

    private static Account cash(String name) {
        return Account.create(WS, name, AccountType.CASH, null, pen("0"), null, null, null, null);
    }

    private static Account card(Integer closing, Integer due, String limit) {
        return Account.create(WS, "Crédito BCP", AccountType.CREDIT_CARD, null, pen("0"), null, closing, due,
                limit == null ? null : pen(limit));
    }

    @Test
    void crea_una_cuenta_normal_y_limpia_el_nombre() {
        Account account = Account.create(WS, "  Mi efectivo ", AccountType.CASH, null, pen("1300"), null, null, null, null);
        assertThat(account.name()).isEqualTo("Mi efectivo");
        assertThat(account.openingBalance()).isEqualTo(pen("1300.00"));
        assertThat(account.currency().getCurrencyCode()).isEqualTo("PEN");
        assertThat(account.archived()).isFalse();
        assertThat(account.isCreditCard()).isFalse();
    }

    @Test
    void el_nombre_es_obligatorio_y_admite_hasta_80_caracteres() {
        for (String bad : new String[] {null, "", "   ", "x".repeat(81)}) {
            assertThat(Expect.thrown(ValidationException.class, () -> cash(bad)).field()).isEqualTo("name");
        }
        assertThat(cash("x".repeat(80)).name()).hasSize(80);
    }

    @Test
    void los_campos_de_tarjeta_solo_se_aceptan_en_tarjetas_de_credito() {
        for (AccountType type : new AccountType[] {AccountType.CASH, AccountType.SAVINGS}) {
            assertThat(Expect.thrown(BusinessRuleException.class, () -> Account.create(WS, "A", type, null, pen("0"), null, 20, null, null)).code())
                    .isEqualTo("CARD_FIELDS_NOT_ALLOWED");
            assertThat(Expect.thrown(BusinessRuleException.class, () -> Account.create(WS, "A", type, null, pen("0"), null, null, 15, null)).code())
                    .isEqualTo("CARD_FIELDS_NOT_ALLOWED");
            assertThat(Expect.thrown(BusinessRuleException.class, () -> Account.create(WS, "A", type, null, pen("0"), null, null, null, pen("100"))).code())
                    .isEqualTo("CARD_FIELDS_NOT_ALLOWED");
        }
        Account card = card(20, 15, "3000");
        assertThat(card.closingDay()).isEqualTo(20);
        assertThat(card.dueDay()).isEqualTo(15);
        assertThat(card.creditLimit()).isEqualTo(pen("3000.00"));
        assertThat(card.isCreditCard()).isTrue();
    }

    @Test
    void una_tarjeta_puede_crearse_sin_dias_ni_limite() {
        assertThat(card(null, null, null).closingDay()).isNull();
    }

    @Test
    void los_dias_van_de_1_a_31_y_el_limite_no_es_negativo() {
        assertThat(Expect.thrown(ValidationException.class, () -> card(0, 15, null)).field()).isEqualTo("closingDay");
        assertThat(Expect.thrown(ValidationException.class, () -> card(20, 32, null)).field()).isEqualTo("dueDay");
        assertThat(card(1, 31, null).dueDay()).isEqualTo(31);
        assertThat(Expect.thrown(ValidationException.class, () -> card(20, 15, "-1")).field()).isEqualTo("creditLimit");
    }

    @Test
    void el_enlace_al_banco_solo_admite_http_y_https() {
        for (String bad : new String[] {"javascript:alert(1)", "ftp://banco.com", "data:text/html,x", "www.banco.com", "http:///x", "https://con espacio.com"}) {
            assertThat(Expect.thrown(ValidationException.class,
                    () -> Account.create(WS, "A", AccountType.SAVINGS, null, pen("0"), bad, null, null, null)).field()).as(bad).isEqualTo("paymentUrl");
        }
        assertThat(Account.create(WS, "A", AccountType.SAVINGS, null, pen("0"), " https://www.bcp.com.pe/login ", null, null, null).paymentUrl())
                .isEqualTo("https://www.bcp.com.pe/login");
        assertThat(Account.create(WS, "A", AccountType.SAVINGS, null, pen("0"), "HTTP://banco.pe", null, null, null).paymentUrl()).isEqualTo("HTTP://banco.pe");
    }

    @Test
    void un_enlace_vacio_o_solo_el_prefijo_cuenta_como_sin_enlace() {
        for (String empty : new String[] {null, "", "  ", "https://", "http://"}) {
            assertThat(Account.create(WS, "A", AccountType.SAVINGS, null, pen("0"), empty, null, null, null).paymentUrl()).isNull();
        }
        assertThat(Expect.thrown(ValidationException.class,
                () -> Account.create(WS, "A", AccountType.SAVINGS, null, pen("0"), "https://x.com/" + "a".repeat(500), null, null, null)).field())
                .isEqualTo("paymentUrl");
    }

    @Test
    void los_montos_no_pueden_pasar_de_lo_que_cabe_en_la_base() {
        assertThat(Expect.thrown(ValidationException.class,
                () -> Account.create(WS, "A", AccountType.CASH, null, pen("1000000000000"), null, null, null, null)).field()).isEqualTo("openingBalance");
        assertThat(Account.create(WS, "A", AccountType.CASH, null, pen("-250.50"), null, null, null, null).openingBalance()).isEqualTo(pen("-250.50"));
    }

    @Test
    void cambiar_datos_conserva_id_espacio_y_archivado() {
        Account original = cash("Efectivo").archive();
        Account changed = original.withChanges("Caja", AccountType.CASH, null, pen("50"), null, null, null, null);
        assertThat(changed.id()).isEqualTo(original.id());
        assertThat(changed.workspaceId()).isEqualTo(WS);
        assertThat(changed.archived()).isTrue();
        assertThat(changed.name()).isEqualTo("Caja");
        assertThat(original.name()).isEqualTo("Efectivo");
    }

    @Test
    void un_tipo_propio_exige_decir_cual_y_los_demas_no_lo_admiten() {
        assertThat(Expect.thrown(ValidationException.class, () -> Account.create(WS, "A", AccountType.CUSTOM, null, pen("0"), null, null, null, null)).field())
                .isEqualTo("customTypeId");
        assertThat(Expect.thrown(ValidationException.class, () -> Account.create(WS, "A", AccountType.CASH, UUID.randomUUID(), pen("0"), null, null, null, null)).field())
                .isEqualTo("customTypeId");
        assertThat(Expect.thrown(BusinessRuleException.class, () -> Account.create(WS, "A", AccountType.CUSTOM, UUID.randomUUID(), pen("0"), null, 20, null, null)).code())
                .isEqualTo("CARD_FIELDS_NOT_ALLOWED");
    }

    @Test
    void dos_cuentas_se_distinguen_por_nombre_tipo_y_moneda() {
        UUID box = UUID.randomUUID();
        Account savings = Account.create(WS, "Interbank", AccountType.SAVINGS, null, pen("0"), null, null, null, null);
        Account custom = Account.create(WS, "Interbank", AccountType.CUSTOM, box, pen("0"), null, null, null, null);
        assertThat(savings.looksLike(Account.create(WS, " INTERBANK", AccountType.SAVINGS, null, pen("5"), null, null, null, null))).isTrue();
        assertThat(savings.looksLike(Account.create(WS, "Interbank", AccountType.CREDIT_CARD, null, pen("0"), null, null, null, null))).isFalse();
        assertThat(savings.looksLike(Account.create(WS, "Interbank", AccountType.SAVINGS, null, Money.of("0", "USD"), null, null, null, null))).isFalse();
        assertThat(custom.looksLike(Account.create(WS, "Interbank", AccountType.CUSTOM, UUID.randomUUID(), pen("0"), null, null, null, null))).isFalse();
        assertThat(custom.looksLike(Account.create(WS, "Interbank", AccountType.CUSTOM, box, pen("0"), null, null, null, null))).isTrue();
    }

    @Test
    void detecta_el_cambio_de_moneda_o_de_ser_tarjeta() {
        Account account = cash("Efectivo");
        assertThat(account.changesCurrencyOrCard(account.withChanges("Otro", AccountType.CASH, null, pen("0"), null, null, null, null))).isFalse();
        assertThat(account.changesCurrencyOrCard(account.withChanges("Efectivo", AccountType.SAVINGS, null, pen("0"), null, null, null, null))).isFalse();
        assertThat(account.changesCurrencyOrCard(account.withChanges("Efectivo", AccountType.CREDIT_CARD, null, pen("0"), null, null, null, null))).isTrue();
        assertThat(account.changesCurrencyOrCard(account.withChanges("Efectivo", AccountType.CASH, null, Money.of("0", "USD"), null, null, null, null))).isTrue();
    }

    @Test
    void la_clave_de_nombre_no_distingue_mayusculas_ni_espacios_de_los_bordes() {
        assertThat(Account.nameKey("  MI Efectivo ")).isEqualTo(Account.nameKey("mi efectivo"));
    }

    @Test
    void el_limite_debe_estar_en_la_moneda_de_la_cuenta() {
        Expect.thrown(IllegalArgumentException.class, () -> Account.create(WS, "T", AccountType.CREDIT_CARD, null, pen("0"), null, 20, 15, Money.of("100", "USD")));
    }
}
