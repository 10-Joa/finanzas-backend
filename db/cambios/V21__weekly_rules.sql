-- =====================================================================
-- Actualiza a mano una base que está en la V20: la deja en la V21. No hace falta si arrancas el backend.
-- Lo escribe db/generar.py a partir de la migración: no lo edites a mano.
-- =====================================================================
BEGIN;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '21') THEN
        RAISE EXCEPTION 'La V21 ya está aplicada en esta base';
    ELSIF NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '20') THEN
        RAISE EXCEPTION 'Antes de la V21 falta aplicar la V20';
    END IF;
END $$;

-- Fijos semanales: cada regla toca un día del mes o un día de la semana (1 = lunes … 7 = domingo).
ALTER TABLE recurring_rules
    ALTER COLUMN day_of_month DROP NOT NULL,
    ADD COLUMN day_of_week smallint CHECK (day_of_week BETWEEN 1 AND 7),
    ADD CONSTRAINT ck_rule_schedule CHECK ((day_of_month IS NULL) <> (day_of_week IS NULL));

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '21', 'weekly rules', 'SQL', 'V21__weekly_rules.sql', 1386879152, current_user, 0, true FROM flyway_schema_history;

COMMIT;
