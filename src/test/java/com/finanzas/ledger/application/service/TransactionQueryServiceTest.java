package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.support.Expect;
import com.finanzas.ledger.application.port.in.TransactionPage;
import com.finanzas.ledger.application.port.in.TransactionQuery;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TransactionQueryServiceTest {

    private final TransactionFixture f = new TransactionFixture();
    private final LedgerScenario s = f.s;

    private static TransactionQuery q(LocalDate from, LocalDate to, UUID account, String type, String status, String cursor, Integer limit) {
        return new TransactionQuery(from, to, account, null, null, type, status, cursor, limit);
    }

    private TransactionPage page(TransactionQuery query) {
        return s.transactionQuery.list(s.viewer(), query).block();
    }

    private Transaction at(LocalDate date, String amount) {
        s.clock.advance(Duration.ofSeconds(1));
        return f.register(f.expense(date, amount, f.cash.id()));
    }

    @Test
    void lista_del_mas_reciente_al_mas_antiguo_y_sin_cursor_cuando_caben_todos() {
        Transaction a = at(LocalDate.of(2026, 12, 3), "1");
        Transaction b = at(LocalDate.of(2026, 12, 5), "2");
        Transaction c = at(LocalDate.of(2026, 12, 5), "3");   // misma fecha que b, creado después: va primero

        TransactionPage page = page(q(null, null, null, null, null, null, null));

        assertThat(page.items()).extracting(Transaction::id).containsExactly(c.id(), b.id(), a.id());
        assertThat(page.nextCursor()).isNull();
    }

    @Test
    void pagina_con_cursor_sin_repetir_ni_saltarse_ninguno() {
        List<Transaction> all = new ArrayList<>();
        for (int i = 1; i <= 7; i++) {
            all.add(at(LocalDate.of(2026, 12, 1 + (i % 3)), String.valueOf(i)));
        }
        List<UUID> seen = new ArrayList<>();
        String cursor = null;
        int pages = 0;
        do {
            TransactionPage p = page(q(null, null, null, null, null, cursor, 3));
            p.items().forEach(t -> seen.add(t.id()));
            cursor = p.nextCursor();
            pages++;
        } while (cursor != null && pages < 10);

        assertThat(pages).isEqualTo(3);
        assertThat(seen).hasSize(7).doesNotHaveDuplicates();
        assertThat(new HashSet<>(seen)).isEqualTo(all.stream().map(Transaction::id).collect(java.util.stream.Collectors.toSet()));
        TransactionPage full = page(q(null, null, null, null, null, null, 200));
        assertThat(seen).isEqualTo(full.items().stream().map(Transaction::id).toList());
    }

    @Test
    void un_movimiento_nuevo_a_mitad_de_la_paginacion_no_rompe_la_posicion() {
        at(LocalDate.of(2026, 12, 1), "1");
        at(LocalDate.of(2026, 12, 2), "2");
        at(LocalDate.of(2026, 12, 3), "3");
        TransactionPage first = page(q(null, null, null, null, null, null, 2));
        Set<UUID> firstIds = new HashSet<>(first.items().stream().map(Transaction::id).toList());

        Transaction newest = at(LocalDate.of(2026, 12, 6), "9");   // aparece «antes» de la primera página
        TransactionPage second = page(q(null, null, null, null, null, first.nextCursor(), 2));

        assertThat(second.items()).hasSize(1);
        assertThat(firstIds).doesNotContain(second.items().get(0).id());
        assertThat(second.items().get(0).id()).isNotEqualTo(newest.id());
    }

    @Test
    void filtra_por_fechas_con_ambos_extremos_incluidos() {
        at(LocalDate.of(2026, 12, 1), "1");
        at(LocalDate.of(2026, 12, 3), "2");
        at(LocalDate.of(2026, 12, 5), "3");
        assertThat(page(q(LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 5), null, null, null, null, null)).items()).hasSize(2);
        assertThat(page(q(LocalDate.of(2026, 12, 4), null, null, null, null, null, null)).items()).hasSize(1);
        assertThat(page(q(null, LocalDate.of(2026, 12, 1), null, null, null, null, null)).items()).hasSize(1);
    }

    @Test
    void el_filtro_por_cuenta_incluye_las_transferencias_que_la_tienen_de_destino() {
        f.register(f.expense("1"));                                         // cash
        f.register(f.transfer("5", f.bank.id(), f.cash.id(), null));       // bank -> cash
        f.register(f.income("7"));                                          // bank

        assertThat(page(q(null, null, f.cash.id(), null, null, null, null)).items()).hasSize(2);
        assertThat(page(q(null, null, f.bank.id(), null, null, null, null)).items()).hasSize(2);
        assertThat(page(q(null, null, f.usd.id(), null, null, null, null)).items()).isEmpty();
    }

    @Test
    void filtra_por_tipo_estado_categoria() {
        f.register(f.expense("1"));
        f.register(f.income("7"));
        f.register(f.withStatus(f.expense("3"), "PLANNED"));

        assertThat(page(q(null, null, null, "income", null, null, null)).items()).hasSize(1);
        assertThat(page(q(null, null, null, "EXPENSE", "PLANNED", null, null)).items()).hasSize(1);
        assertThat(page(q(null, null, null, null, "POSTED", null, null)).items()).hasSize(2);
        assertThat(page(new TransactionQuery(null, null, null, f.salary.id(), null, null, null, null, null)).items()).hasSize(1);
    }

    @Test
    void parametros_invalidos_son_errores_claros() {
        assertThat(Expect.thrown(BusinessRuleException.class,
                () -> page(q(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1), null, null, null, null, null))).code()).isEqualTo("INVALID_RANGE");
        assertThat(Expect.thrown(ValidationException.class, () -> page(q(null, null, null, "OTRO", null, null, null))).field()).isEqualTo("type");
        assertThat(Expect.thrown(ValidationException.class, () -> page(q(null, null, null, null, "HECHO", null, null))).field()).isEqualTo("status");
        assertThat(Expect.thrown(ValidationException.class, () -> page(q(null, null, null, null, null, "basura", null))).field()).isEqualTo("cursor");
        assertThat(Expect.thrown(ValidationException.class, () -> page(q(null, null, null, null, null, null, 0))).field()).isEqualTo("limit");
        assertThat(Expect.thrown(ValidationException.class, () -> page(q(null, null, null, null, null, null, 201))).field()).isEqualTo("limit");
        assertThat(page(q(null, null, null, null, null, null, 200)).items()).isEmpty();
    }

    @Test
    void un_espacio_no_ve_los_movimientos_de_otro_ni_con_un_cursor_manipulado() {
        Transaction t = f.register(f.expense("10"));
        var other = s.access(s.ws2, WorkspaceRole.VIEWER);

        assertThat(s.transactionQuery.list(other, q(null, null, null, null, null, null, null)).block().items()).isEmpty();
        assertThat(Expect.thrown(NotFoundException.class, () -> s.transactionQuery.get(other, t.id()).block()).code()).isEqualTo("NOT_FOUND");
        String cursor = com.finanzas.ledger.domain.TransactionCursor.of(t).encode();
        assertThat(s.transactionQuery.list(other, q(null, null, null, null, null, cursor, null)).block().items()).isEmpty();
    }

    @Test
    void cualquier_miembro_lee_y_consulta_el_detalle() {
        Transaction t = f.register(f.expense("10"));
        assertThat(s.transactionQuery.get(s.viewer(), t.id()).block().id()).isEqualTo(t.id());
        assertThat(Expect.thrown(NotFoundException.class, () -> s.transactionQuery.get(s.viewer(), UUID.randomUUID()).block()).code()).isEqualTo("NOT_FOUND");
    }
}
