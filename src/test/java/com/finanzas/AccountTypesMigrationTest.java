package com.finanzas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.finanzas.support.PostgresDatabase;
import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

/** V13 sobre una base con cuentas: las de «Banco» pasan a cuenta de ahorro y no se pierde nada. */
@Testcontainers(disabledWithoutDocker = true)
class AccountTypesMigrationTest {

    @Test
    void convierte_las_cuentas_de_banco_en_cuentas_de_ahorro() throws Exception {
        String url = PostgresDatabase.emptyDatabase("migracion_v13");
        Flyway.configure().dataSource(url, null, null).target("12").load().migrate();
        try (var connection = DriverManager.getConnection(url); var sql = connection.createStatement()) {
            sql.execute("INSERT INTO workspaces (id, name, base_currency, timezone) VALUES ('00000000-0000-0000-0000-000000000001', 'Hogar', 'PEN', 'America/Lima')");
            for (String type : new String[] {"CASH", "BANK", "SAVINGS", "CREDIT_CARD"}) {
                sql.execute("INSERT INTO accounts (workspace_id, name, type, currency, opening_balance) "
                        + "VALUES ('00000000-0000-0000-0000-000000000001', '" + type + "', '" + type + "', 'PEN', 10)");
            }
            Flyway.configure().dataSource(url, null, null).load().migrate();
            var rows = sql.executeQuery("SELECT string_agg(name || '=' || type || ':' || opening_balance, ' ' ORDER BY name) FROM accounts");
            rows.next();
            assertThat(rows.getString(1)).isEqualTo("BANK=SAVINGS:10.00 CASH=CASH:10.00 CREDIT_CARD=CREDIT_CARD:10.00 SAVINGS=SAVINGS:10.00");
            String copy = "INSERT INTO accounts (workspace_id, name, type, currency) VALUES ('00000000-0000-0000-0000-000000000001', 'cash', ";
            sql.execute(copy + "'SAVINGS', 'PEN')");
            sql.execute(copy + "'CASH', 'USD')");
            assertThatThrownBy(() -> sql.execute(copy + "'CASH', 'PEN')")).hasMessageContaining("ux_accounts_name");
        }
    }
}
