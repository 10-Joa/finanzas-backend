-- =====================================================================
-- Actualiza a mano una base que está en la V18: la deja en la V19. No hace falta si arrancas el backend.
-- Lo escribe db/generar.py a partir de la migración: no lo edites a mano.
-- =====================================================================
BEGIN;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '19') THEN
        RAISE EXCEPTION 'La V19 ya está aplicada en esta base';
    ELSIF NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '18') THEN
        RAISE EXCEPTION 'Antes de la V19 falta aplicar la V18';
    END IF;
END $$;

-- Un plan tiene de 1 a 120 cuotas (ADR 0043): el API ya lo exigía y ahora también la base, por si el dato llega por otro lado.
ALTER TABLE installment_plans ADD CONSTRAINT ck_installment_plans_count CHECK (installments_count BETWEEN 1 AND 120);

-- Cuándo se le recordó que su cuenta se va a eliminar, para no repetir el aviso.
ALTER TABLE users ADD COLUMN deletion_reminded_at timestamptz;

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '19', 'installments limit and deletion reminder', 'SQL', 'V19__installments_limit_and_deletion_reminder.sql', -924527689, current_user, 0, true FROM flyway_schema_history;

COMMIT;
