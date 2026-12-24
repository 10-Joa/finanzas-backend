package com.finanzas.ledger.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.ledger.domain.ExchangeRate;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.PostgresDatabase;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.core.DatabaseClient;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class R2dbcExchangeRateRepositoryTest {

    private static final Currency USD = Currency.getInstance("USD");
    private static final Currency PEN = Currency.getInstance("PEN");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 7);

    private final DatabaseClient db = PostgresDatabase.client();
    private final R2dbcExchangeRateRepository repository = new R2dbcExchangeRateRepository(db);

    private WorkspaceId workspace() {
        WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
        db.sql("INSERT INTO workspaces (id, name, base_currency, timezone) VALUES ('" + ws.value() + "', 'Hogar', 'PEN', 'America/Lima')")
                .fetch().rowsUpdated().block();
        return ws;
    }

    private static ExchangeRate rate(String value, LocalDate date) {
        return ExchangeRate.manual(USD, PEN, date, new BigDecimal(value));
    }

    @Test
    void reemplaza_solo_el_de_ese_espacio_par_y_dia_y_conserva_su_id() {
        WorkspaceId home = workspace();
        WorkspaceId other = workspace();
        ExchangeRate first = repository.upsert(home, rate("3.74", TODAY)).block();
        repository.save(home, rate("3.60", TODAY.minusDays(1))).block();
        repository.save(other, rate("3.50", TODAY)).block();

        ExchangeRate corrected = repository.upsert(home, rate("3.80", TODAY)).block();

        assertThat(corrected.id()).isEqualTo(first.id());
        assertThat(repository.findLatest(home, USD, PEN, TODAY).block()).isEqualTo(corrected);
        assertThat(repository.list(home, null, null).collectList().block()).extracting(ExchangeRate::rate)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("3.80"), new BigDecimal("3.60"));
        assertThat(repository.findLatest(other, USD, PEN, TODAY).block().rate()).isEqualByComparingTo("3.50");
    }
}
