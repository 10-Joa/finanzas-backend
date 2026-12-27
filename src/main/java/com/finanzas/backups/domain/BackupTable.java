package com.finanzas.backups.domain;

import static com.finanzas.backups.domain.Column.Kind.BOOLEAN;
import static com.finanzas.backups.domain.Column.Kind.CURRENCY;
import static com.finanzas.backups.domain.Column.Kind.DATE;
import static com.finanzas.backups.domain.Column.Kind.ID;
import static com.finanzas.backups.domain.Column.Kind.INSTANT;
import static com.finanzas.backups.domain.Column.Kind.KEY;
import static com.finanzas.backups.domain.Column.Kind.NAME;
import static com.finanzas.backups.domain.Column.Kind.NUMBER;
import static com.finanzas.backups.domain.Column.Kind.PHOTO;
import static com.finanzas.backups.domain.Column.Kind.TEXT;
import static com.finanzas.backups.domain.Column.Kind.URL;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Las tablas de la copia, en el orden en que se cargan: cada una después de las que menciona. Van también las filas
 * borradas: un pago borrado sigue diciendo que ese mes del fijo ya se generó. Una columna nueva en la base se añade aquí
 * o a las que no se copian ({@code BackupTest} lo exige).
 */
public enum BackupTable {
    ACCOUNT_TYPES(of(ID, "id"), of(NAME, "name"), saved()),
    ACCOUNTS(of(ID, "id", "custom_type_id"), of(NAME, "name"), of(TEXT, "type"), of(CURRENCY, "currency"), of(BOOLEAN, "archived"),
            of(URL, "payment_url"), of(NUMBER, "opening_balance", "closing_day", "due_day", "credit_limit"), saved()),
    CARD_STATEMENTS(of(ID, "id", "account_id"), of(TEXT, "period"), of(DATE, "closing_date", "due_date"),
            of(NUMBER, "statement_amount", "minimum_payment"), of(INSTANT, "paid_at", "created_at", "updated_at")),
    CATEGORIES(of(ID, "id", "parent_id"), of(NAME, "name"), of(TEXT, "kind"), of(BOOLEAN, "archived"), saved()),
    PROJECTS(of(ID, "id"), of(NAME, "name"), of(TEXT, "status", "location", "responsible", "note"), of(NUMBER, "budget_total"),
            of(DATE, "start_date", "end_date"), saved()),
    PROJECT_AREAS(of(ID, "id", "project_id"), of(NAME, "name"), of(NUMBER, "sort_order"), saved()),
    PROJECT_ITEMS(of(ID, "id", "project_id", "area_id"), of(NAME, "name"), of(NUMBER, "budget_amount", "sort_order"),
            of(DATE, "start_date", "end_date"), saved()),
    TRANSACTIONS(of(ID, "id", "account_id", "to_account_id", "category_id", "project_id", "project_item_id"), of(DATE, "date"),
            of(TEXT, "type", "status", "note"), of(NUMBER, "amount", "to_amount", "exchange_rate", "amount_base"),
            of(KEY, "idempotency_key"), saved()),
    EXCHANGE_RATES(of(ID, "id"), of(CURRENCY, "from_currency", "to_currency"), of(DATE, "date"), of(NUMBER, "rate"),
            of(TEXT, "source"), of(INSTANT, "created_at")),
    RECURRING_RULES(of(ID, "id", "account_id", "category_id"), of(NAME, "name"), of(TEXT, "type"), of(NUMBER, "amount", "day_of_month"),
            of(BOOLEAN, "is_estimated", "active"), of(DATE, "start_date", "end_date", "next_run"), saved()),
    INSTALLMENT_PLANS(of(ID, "id", "card_account_id", "purchase_transaction_id"), of(NAME, "description"),
            of(NUMBER, "principal_amount", "installments_count", "annual_rate"), of(TEXT, "interest_type", "status"),
            of(DATE, "first_due_date"), saved()),
    INSTALLMENTS(of(ID, "id", "plan_id", "payment_transaction_id", "interest_transaction_id"), of(NUMBER, "number", "estimated_amount", "actual_amount"),
            of(DATE, "due_date"), of(TEXT, "status"), of(INSTANT, "created_at", "updated_at")),
    ASSETS(of(ID, "id"), of(TEXT, "kind", "mime"), of(NUMBER, "size_bytes"), of(INSTANT, "created_at")),
    ASSET_CONTENTS(of(ID, "asset_id"), of(PHOTO, "content")),
    SAVINGS_GOALS(of(ID, "id", "linked_account_id", "cover_asset_id"), of(NAME, "name"), of(CURRENCY, "currency"),
            of(TEXT, "status", "date_precision", "destination", "duration_label", "motivation_quote", "notes"),
            of(NUMBER, "target_amount", "planned_monthly", "expected_return_rate", "priority"), of(DATE, "target_date"),
            of(INSTANT, "achieved_at"), saved()),
    GOAL_PLACES(of(ID, "id", "goal_id"), of(NAME, "name"), of(TEXT, "note"), of(NUMBER, "estimated_cost", "sort_order"),
            of(BOOLEAN, "visited"), saved()),
    GOAL_ITEMS(of(ID, "id", "goal_id"), of(NAME, "name"), of(NUMBER, "amount", "sort_order"), saved()),
    SAVINGS_CONTRIBUTIONS(of(ID, "id", "goal_id", "transaction_id"), of(DATE, "date"), of(NUMBER, "amount"), of(TEXT, "note"),
            of(INSTANT, "created_at", "deleted_at")),
    BUDGETS(of(ID, "id", "category_id"), of(DATE, "month"), of(NUMBER, "limit_amount"), of(INSTANT, "created_at", "updated_at"));

    private static final int ROWS_AT_ONCE = 200;
    private static final List<String> PHOTO_TYPES = List.of("image/jpeg", "image/png", "image/webp");

    private final Map<String, Column> columns = new LinkedHashMap<>();

    @SafeVarargs
    BackupTable(List<Column>... groups) {
        Arrays.stream(groups).flatMap(List::stream).forEach(column -> columns.put(column.name(), column));
    }

    private static List<Column> of(Column.Kind kind, String... names) {
        return Arrays.stream(names).map(name -> new Column(name, kind)).toList();
    }

    private static List<Column> saved() {
        return of(INSTANT, "created_at", "updated_at", "deleted_at");
    }

    public static BackupTable named(Object name) {
        return Arrays.stream(values()).filter(table -> table.table().equals(name)).findFirst()
                .orElseThrow(() -> Backup.invalid("tiene datos que esta versión no conoce"));
    }

    public String table() {
        return name().toLowerCase(Locale.ROOT);
    }

    public List<String> columns() {
        return List.copyOf(columns.keySet());
    }

    /** Las fotos, de una en una: pesan. */
    public int rowsAtOnce() {
        return this == ASSET_CONTENTS ? 1 : ROWS_AT_ONCE;
    }

    /** La fila lista para guardar en el espacio nuevo. */
    public Map<String, Object> accept(Map<?, ?> row, UnaryOperator<UUID> newId) {
        Map<String, Object> accepted = new LinkedHashMap<>();
        row.forEach((name, value) -> {
            Column column = columns.get(name);
            if (column == null) {
                throw Backup.invalid("tiene datos que esta versión no conoce");
            }
            accepted.put(column.name(), column.accept(value, newId));
        });
        if (this == ASSETS && !PHOTO_TYPES.contains(accepted.get("mime"))) {
            throw Backup.invalid("tiene una foto de un tipo no permitido");
        }
        return accepted;
    }
}
