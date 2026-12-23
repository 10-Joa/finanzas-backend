package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.ledger.application.port.in.TransactionCommand;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.domain.BusinessRuleException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

/** Un movimiento solo se vincula a un proyecto y un trabajo que el módulo de proyectos acepte. */
class ProjectLinksTest {

    private final TransactionFixture f = new TransactionFixture();
    private final LedgerScenario s = f.s;
    private final UUID project = UUID.randomUUID();
    private final UUID item = UUID.randomUUID();

    private TransactionCommand linked(UUID projectId, UUID itemId, LocalDate date, String status) {
        return new TransactionCommand("EXPENSE", date, BigDecimal.TEN, f.cash.id(), status, null, null, null, f.food.id(), "nota",
                projectId, itemId);
    }

    private void rejectForeignItems() {
        s.projectLinkValidators.add((ws, projectId, itemId) -> itemId == null || itemId.equals(item) ? Mono.empty()
                : Mono.error(new BusinessRuleException("ITEM_NOT_IN_PROJECT", "de otro proyecto")));
    }

    @Test
    void se_comprueba_al_registrar_y_al_editar() {
        rejectForeignItems();
        assertThat(Expect.thrown(BusinessRuleException.class, () -> f.register(linked(project, UUID.randomUUID(), TransactionFixture.TODAY, null))).code())
                .isEqualTo("ITEM_NOT_IN_PROJECT");
        assertThat(s.transactions.all()).isEmpty();

        Transaction ok = f.register(linked(project, item, TransactionFixture.TODAY, null));
        assertThat(Expect.thrown(BusinessRuleException.class, () -> s.update.update(s.editor(), ok.id(),
                linked(project, UUID.randomUUID(), TransactionFixture.TODAY, null)).block()).code()).isEqualTo("ITEM_NOT_IN_PROJECT");
        assertThat(s.transactions.findById(s.ws1, ok.id()).block().projectItemId()).isEqualTo(item);
    }

    @Test
    void los_programados_de_un_proyecto_salen_por_fecha() {
        LocalDate today = TransactionFixture.TODAY;
        f.register(linked(project, null, today.plusDays(20), "PLANNED"));
        s.clock.advance(Duration.ofMinutes(1));   // creado después, pero vence antes
        Transaction next = f.register(linked(project, item, today.plusDays(5), "PLANNED"));
        f.register(linked(project, null, today, null));
        f.register(linked(UUID.randomUUID(), null, today, "PLANNED"));

        List<RegisteredTransaction> planned = s.facade.plannedExpensesOfProject(s.viewer(), project).collectList().block();
        assertThat(planned).extracting(RegisteredTransaction::date).containsExactly(today.plusDays(5), today.plusDays(20));
        assertThat(planned.get(0)).isEqualTo(new RegisteredTransaction(next.id(), "EXPENSE", "PLANNED", today.plusDays(5),
                next.amount().amount(), "PEN", null, null, f.cash.id(), null, null, f.food.id(), "nota", project, item, next.createdBy().value(),
                next.createdAt(), 0));
    }
}
