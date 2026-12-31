-- Fijos semanales: cada regla toca un día del mes o un día de la semana (1 = lunes … 7 = domingo).
ALTER TABLE recurring_rules
    ALTER COLUMN day_of_month DROP NOT NULL,
    ADD COLUMN day_of_week smallint CHECK (day_of_week BETWEEN 1 AND 7),
    ADD CONSTRAINT ck_rule_schedule CHECK ((day_of_month IS NULL) <> (day_of_week IS NULL));
