-- =====================================================================
-- Actualiza a mano una base que está en la V17: la deja en la V18. No hace falta si arrancas el backend.
-- Lo escribe db/generar.py a partir de la migración: no lo edites a mano.
-- =====================================================================
BEGIN;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '18') THEN
        RAISE EXCEPTION 'La V18 ya está aplicada en esta base';
    ELSIF NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '17') THEN
        RAISE EXCEPTION 'Antes de la V18 falta aplicar la V17';
    END IF;
END $$;

-- El color de la app que eligió la persona (ADR 0040). Solo añade: quien ya tenía cuenta sigue en verde.
ALTER TABLE users ADD COLUMN accent_color text NOT NULL DEFAULT 'GREEN'
    CHECK (accent_color IN ('GREEN', 'TEAL', 'BLUE', 'INDIGO', 'PURPLE', 'PINK', 'TERRACOTTA', 'GRAPHITE'));

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '18', 'accent color', 'SQL', 'V18__accent_color.sql', -1724406173, current_user, 0, true FROM flyway_schema_history;

COMMIT;
