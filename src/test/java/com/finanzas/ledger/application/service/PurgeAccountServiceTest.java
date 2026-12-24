package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.support.Expect;
import com.finanzas.ledger.application.port.in.AccountDeletionPreview;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.NotFoundException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class PurgeAccountServiceTest {

    private final TransactionFixture f = new TransactionFixture();
    private final LedgerScenario s = f.s;

    @Test
    void la_vista_previa_dice_cuantos_movimientos_y_que_saldos_cambian() {
        f.register(f.income("500"));
        f.register(f.transfer("100", f.bank.id(), f.cash.id(), null));
        f.register(f.transfer("30", f.cash.id(), f.bank.id(), null));
        f.register(f.transfer("37", f.bank.id(), f.usd.id(), "10"));
        f.register(f.withStatus(f.transfer("999", f.bank.id(), f.cash.id(), null), "PLANNED"));
        f.register(f.expense("5"));   // de otra cuenta

        AccountDeletionPreview preview = s.purge.preview(s.editor(), f.bank.id()).block();

        assertThat(preview.transactions()).isEqualTo(5);
        assertThat(preview.affectedAccounts())
                .extracting(AccountDeletionPreview.AffectedAccount::accountId, AccountDeletionPreview.AffectedAccount::change)
                .containsExactly(tuple(f.cash.id(), Money.of("-70", "PEN")), tuple(f.usd.id(), Money.of("-10", "USD")));
        assertThat(s.accounts.isDeleted(f.bank.id())).isFalse();
    }

    @Test
    void borra_la_cuenta_con_sus_movimientos_avisa_a_los_modulos_y_deja_libre_el_nombre() {
        Transaction income = f.register(f.income("500"));
        Transaction transfer = f.register(f.transfer("30", f.cash.id(), f.bank.id(), null));
        Transaction other = f.register(f.expense("5"));
        List<UUID> told = new ArrayList<>();
        s.deletionParticipants.add((access, id) -> Mono.fromRunnable(() -> told.add(id)));
        s.accounts.update(f.bank.archive()).block();   // también vale para una archivada

        s.purge.purge(s.owner(), f.bank.id()).block();

        assertThat(s.accounts.isDeleted(f.bank.id())).isTrue();
        assertThat(s.transactions.isDeleted(income.id())).isTrue();
        assertThat(s.transactions.isDeleted(transfer.id())).isTrue();
        assertThat(s.transactions.isDeleted(other.id())).isFalse();
        assertThat(told).containsExactlyInAnyOrder(income.id(), transfer.id());
        assertThat(s.createAccount(s.editor(), s.cash("Interbank")).id()).isNotEqualTo(f.bank.id());
    }

    @Test
    void en_uso_por_otro_modulo_no_borra_nada() {
        Transaction income = f.register(f.income("500"));
        s.contributors.add((ws, id) -> Mono.just(id.equals(f.bank.id())));

        assertThat(Expect.thrown(ConflictException.class, () -> s.purge.purge(s.owner(), f.bank.id()).block()).code())
                .isEqualTo("ACCOUNT_IN_USE");
        assertThat(s.transactions.isDeleted(income.id())).isFalse();
    }

    @Test
    void solo_el_dueno_borra_y_solo_quien_edita_ve_la_vista_previa() {
        Expect.thrown(ForbiddenException.class, () -> s.purge.purge(s.editor(), f.bank.id()).block());
        Expect.thrown(ForbiddenException.class, () -> s.purge.preview(s.viewer(), f.bank.id()).block());
        var other = s.access(s.ws2, WorkspaceRole.OWNER);
        Expect.thrown(NotFoundException.class, () -> s.purge.purge(other, f.bank.id()).block());
        Expect.thrown(NotFoundException.class, () -> s.purge.preview(other, f.bank.id()).block());
        assertThat(s.accounts.isDeleted(f.bank.id())).isFalse();
    }
}
