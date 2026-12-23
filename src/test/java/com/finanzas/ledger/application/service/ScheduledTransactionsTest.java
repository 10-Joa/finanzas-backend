package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.application.port.in.CategoryCommand;
import com.finanzas.ledger.domain.Category;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

/** Lo que ledger ofrece a los módulos que programan dinero (reglas recurrentes, cuotas). */
class ScheduledTransactionsTest {

    private final TransactionFixture f = new TransactionFixture();
    private final LedgerScenario s = f.s;

    private Category newCategory(String name) {
        return s.manageCategories.create(s.editor(), new CategoryCommand(name, "EXPENSE", null)).block();
    }

    private NewTransaction expense(UUID category) {
        return new NewTransaction("EXPENSE", TransactionFixture.TODAY, BigDecimal.TEN, f.cash.id(), null, null, null, category, "Gimnasio",
                null, null, null);
    }

    private void check(String type, UUID account, UUID category, UUID current) {
        s.facade.checkReferences(s.editor(), type, account, category, current).block();
    }

    @Test
    void una_categoria_que_usa_otro_modulo_se_archiva_en_vez_de_borrarse_y_lo_programado_sigue() {
        Category gym = newCategory("Gym");
        s.categoryContributors.add((ws, id) -> Mono.just(id.equals(gym.id())));

        s.manageCategories.delete(s.editor(), gym.id()).block();

        assertThat(s.categories.findById(s.ws1, gym.id()).block().archived()).isTrue();
        assertThat(Expect.thrown(ValidationException.class,
                () -> s.facade.registerTransaction(s.editor(), expense(gym.id()), null).block()).field()).isEqualTo("categoryId");
        assertThat(s.facade.registerScheduled(s.editor(), expense(gym.id()), "rule:1:2026-12").block().status()).isEqualTo("POSTED");
    }

    @Test
    void no_se_cambia_el_tipo_de_una_categoria_que_usa_otro_modulo() {
        Category gym = newCategory("Gym");
        s.categoryContributors.add((ws, id) -> Mono.just(id.equals(gym.id())));

        assertThat(Expect.thrown(BusinessRuleException.class, () -> s.manageCategories.update(s.editor(), gym.id(),
                new CategoryCommand("Gym", "INCOME", null)).block()).code()).isEqualTo("CATEGORY_KIND_MISMATCH");
    }

    @Test
    void comprueba_la_cuenta_y_la_categoria_antes_de_programar() {
        check("EXPENSE", f.cash.id(), f.food.id(), null);

        assertThat(Expect.thrown(ValidationException.class, () -> check("EXPENSE", UUID.randomUUID(), f.food.id(), null)).field())
                .isEqualTo("accountId");
        assertThat(Expect.thrown(ValidationException.class, () -> check("EXPENSE", f.cash.id(), UUID.randomUUID(), null)).field())
                .isEqualTo("categoryId");
        assertThat(Expect.thrown(BusinessRuleException.class, () -> check("INCOME", f.cash.id(), f.food.id(), null)).code())
                .isEqualTo("CATEGORY_KIND_MISMATCH");
    }

    @Test
    void una_categoria_archivada_solo_se_acepta_si_ya_la_tenia() {
        Category gym = newCategory("Gym");
        s.categories.update(gym.archive()).block();

        assertThat(Expect.thrown(ValidationException.class, () -> check("EXPENSE", f.cash.id(), gym.id(), null)).field())
                .isEqualTo("categoryId");
        check("EXPENSE", f.cash.id(), gym.id(), gym.id());
    }
}
