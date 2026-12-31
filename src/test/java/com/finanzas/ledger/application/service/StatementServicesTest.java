package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.support.Expect;
import com.finanzas.ledger.application.port.in.StatementCommand;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.domain.CardStatement;
import com.finanzas.ledger.domain.StatementPeriod;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StatementServicesTest {

    private final LedgerScenario s = new LedgerScenario();
    private final Account card = s.createAccount(s.editor(), s.card("Crédito BCP"));

    private static StatementCommand december() {
        return new StatementCommand(LocalDate.of(2026, 12, 20), LocalDate.of(2027, 1, 15), new BigDecimal("850"), new BigDecimal("120"), null, null);
    }

    @Test
    void guarda_el_estado_de_un_mes_con_los_montos_en_la_moneda_de_la_tarjeta() {
        CardStatement st = s.manageStatements.upsert(s.editor(), card.id(), "2026-12", december()).block();

        assertThat(st.accountId()).isEqualTo(card.id());
        assertThat(st.period().toString()).isEqualTo("2026-12");
        assertThat(st.closingDate()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(st.dueDate()).isEqualTo(LocalDate.of(2027, 1, 15));
        assertThat(st.statementAmount().amount()).isEqualByComparingTo("850");
        assertThat(st.statementAmount().currency().getCurrencyCode()).isEqualTo("PEN");
        assertThat(s.statements.all()).hasSize(1);
    }

    @Test
    void es_idempotente_por_mes_si_existe_se_actualiza() {
        s.manageStatements.upsert(s.editor(), card.id(), "2026-12", december()).block();
        s.manageStatements.upsert(s.editor(), card.id(), "2026-12",
                new StatementCommand(LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 17), new BigDecimal("900"), null, null, null)).block();

        assertThat(s.statements.all()).hasSize(1);
        CardStatement st = s.statements.all().get(0);
        assertThat(st.closingDate()).isEqualTo(LocalDate.of(2026, 12, 22));
        assertThat(st.statementAmount().amount()).isEqualByComparingTo("900");
        assertThat(st.minimumPayment()).isNull();
    }

    @Test
    void al_actualizar_conserva_la_marca_de_pagado() {
        Instant paid = Instant.parse("2027-01-10T15:00:00Z");
        s.statements.preload(CardStatement.of(card, StatementPeriod.parse("2026-12"), LocalDate.of(2026, 12, 20),
                LocalDate.of(2027, 1, 15), null, null, paid));

        CardStatement st = s.manageStatements.upsert(s.editor(), card.id(), "2026-12", december()).block();

        assertThat(st.paidAt()).isEqualTo(paid);
        assertThat(s.statements.all().get(0).paidAt()).isEqualTo(paid);
    }

    @Test
    void lista_los_estados_el_mas_reciente_primero_y_un_visualizador_puede_verlos() {
        s.manageStatements.upsert(s.editor(), card.id(), "2026-11", new StatementCommand(LocalDate.of(2026, 11, 20), LocalDate.of(2026, 12, 15), null, null, null, null)).block();
        s.manageStatements.upsert(s.editor(), card.id(), "2026-12", december()).block();

        List<CardStatement> list = s.manageStatements.list(s.viewer(), card.id()).collectList().block();
        assertThat(list).extracting(x -> x.period().toString()).containsExactly("2026-12", "2026-11");
    }

    @Test
    void una_cuenta_que_no_es_tarjeta_responde_not_a_credit_card_al_listar_y_al_guardar() {
        Account cash = s.createAccount(s.editor(), s.cash("Efectivo"));
        assertThat(Expect.thrown(BusinessRuleException.class, () -> s.manageStatements.list(s.viewer(), cash.id()).collectList().block()).code())
                .isEqualTo("NOT_A_CREDIT_CARD");
        assertThat(Expect.thrown(BusinessRuleException.class, () -> s.manageStatements.upsert(s.editor(), cash.id(), "2026-12", december()).block()).code())
                .isEqualTo("NOT_A_CREDIT_CARD");
        assertThat(s.statements.all()).isEmpty();
    }

    @Test
    void periodo_o_fechas_invalidos_son_validation_error() {
        assertThat(Expect.thrown(ValidationException.class, () -> s.manageStatements.upsert(s.editor(), card.id(), "2026-13", december()).block()).field())
                .isEqualTo("period");
        assertThat(Expect.thrown(ValidationException.class, () -> s.manageStatements.upsert(s.editor(), card.id(), "diciembre", december()).block()).field())
                .isEqualTo("period");
        assertThat(Expect.thrown(ValidationException.class, () -> s.manageStatements.upsert(s.editor(), card.id(), "2026-12",
                new StatementCommand(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 10), null, null, null, null)).block()).field()).isEqualTo("dueDate");
        assertThat(Expect.thrown(ValidationException.class, () -> s.manageStatements.upsert(s.editor(), card.id(), "2026-12",
                new StatementCommand(null, LocalDate.of(2027, 1, 15), null, null, null, null)).block()).field()).isEqualTo("closingDate");
        assertThat(s.statements.all()).isEmpty();
    }

    @Test
    void guardar_exige_editor_y_una_cuenta_del_espacio() {
        assertThat(Expect.thrown(ForbiddenException.class, () -> s.manageStatements.upsert(s.viewer(), card.id(), "2026-12", december()).block()).code())
                .isEqualTo("ROLE_INSUFFICIENT");
        var other = s.access(s.ws2, WorkspaceRole.OWNER);
        assertThat(Expect.thrown(NotFoundException.class, () -> s.manageStatements.upsert(other, card.id(), "2026-12", december()).block()).code())
                .isEqualTo("NOT_FOUND");
        assertThat(Expect.thrown(NotFoundException.class, () -> s.manageStatements.list(other, card.id()).collectList().block()).code())
                .isEqualTo("NOT_FOUND");
        assertThat(Expect.thrown(NotFoundException.class, () -> s.manageStatements.list(s.viewer(), UUID.randomUUID()).collectList().block()).code())
                .isEqualTo("NOT_FOUND");
        assertThat(s.statements.all()).isEmpty();
    }
}
