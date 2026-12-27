package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.support.Expect;
import com.finanzas.ledger.api.TransactionOwner;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.EntityChangedEvent;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class RestoreTransactionServiceTest {

    private final TransactionFixture f = new TransactionFixture();
    private final LedgerScenario s = f.s;
    private final List<TransactionOwner> owners = new ArrayList<>();
    private final RestoreTransactionService restore = new RestoreTransactionService(s.transactions, s.assembler, s.projectLinks, s.context, owners,
            s.tx, s.events, s.clock, s.changes);

    private Transaction deleted() {
        Transaction t = f.register(f.expense("25"));
        s.delete.delete(s.editor(), t.id()).block();
        s.events.published().clear();
        s.changeEvents.published().clear();
        return t;
    }

    @Test
    void vuelve_tal_como_estaba() {
        Transaction t = deleted();
        assertThat(restore.restore(s.editor(), t.id()).block()).isEqualTo(t);
        assertThat(s.transactions.findById(s.ws1, t.id()).block()).isEqualTo(t);
        assertThat(s.events.published()).hasSize(1);
        assertThat(s.changeEvents.published()).singleElement().extracting("action", "entityId").containsExactly("RESTORE", t.id());
    }

    @Test
    void solo_lo_borrado_y_solo_en_el_propio_espacio() {
        Transaction alive = f.register(f.expense("5"));
        Expect.thrown(NotFoundException.class, () -> restore.restore(s.editor(), alive.id()).block());
        Transaction t = deleted();
        Expect.thrown(NotFoundException.class, () -> restore.restore(s.access(s.ws2, WorkspaceRole.OWNER), t.id()).block());
        Expect.thrown(ForbiddenException.class, () -> restore.restore(s.viewer(), t.id()).block());
        assertThat(s.transactions.isDeleted(t.id())).isTrue();
    }

    @Test
    void no_restaura_lo_que_es_de_otro_modulo() {
        Transaction t = deleted();
        owners.add((ws, id, key) -> Mono.just(id.equals(t.id())));
        assertThat(Expect.thrown(ConflictException.class, () -> restore.restore(s.editor(), t.id()).block()).code())
                .isEqualTo("TRANSACTION_NOT_RESTORABLE");
        assertThat(s.transactions.isDeleted(t.id())).isTrue();
    }

    @Test
    void con_la_cuenta_archivada_si_y_con_la_cuenta_borrada_no() {
        Transaction t = deleted();
        s.accounts.update(f.cash.archive()).block();
        restore.restore(s.editor(), t.id()).block();
        s.delete.delete(s.editor(), t.id()).block();
        s.accounts.markDeleted(s.ws1, f.cash.id(), s.clock.instant()).block();
        assertThat(Expect.thrown(ValidationException.class, () -> restore.restore(s.editor(), t.id()).block()).field()).isEqualTo("accountId");
    }

    @Test
    void cada_cambio_de_un_movimiento_queda_anunciado() {
        Transaction t = f.register(f.withStatus(f.expense("25"), "PLANNED"));
        s.update.update(s.editor(), t.id(), f.withStatus(f.expense("30"), "PLANNED")).block();
        s.confirm.confirm(s.editor(), t.id()).block();
        s.delete.delete(s.editor(), t.id()).block();
        List<EntityChangedEvent> events = s.changeEvents.published().stream().map(EntityChangedEvent.class::cast)
                .filter(e -> e.entity().equals("transaction")).toList();
        assertThat(events).extracting(EntityChangedEvent::action).containsExactly("CREATE", "UPDATE", "CONFIRM", "DELETE");
        assertThat(events.get(1).changes()).containsEntry("amount", Map.of("before", new BigDecimal("25.00"), "after", new BigDecimal("30.00")))
                .containsOnlyKeys("amount", "type", "date", "accountId", "categoryId");
        assertThat(events.get(2).changes()).containsEntry("status", Map.of("before", "PLANNED", "after", "POSTED"))
                .containsEntry("amount", Map.of("before", new BigDecimal("30.00"), "after", new BigDecimal("30.00")));
    }
}
