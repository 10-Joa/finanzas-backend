-- =====================================================================
-- Actualiza a mano una base que está en la V14: la deja en la V15. No hace falta si arrancas el backend.
-- Lo escribe db/generar.py a partir de la migración: no lo edites a mano.
-- =====================================================================
BEGIN;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '15') THEN
        RAISE EXCEPTION 'La V15 ya está aplicada en esta base';
    ELSIF NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '14') THEN
        RAISE EXCEPTION 'Antes de la V15 falta aplicar la V14';
    END IF;
END $$;

-- Eliminar un espacio propio (ADR 0035). Solo añade: no cambia ningún dato.
ALTER TABLE workspaces ADD COLUMN deletion_at timestamptz;   -- cuándo se borra; NULL: su dueño no lo ha pedido
CREATE INDEX ix_workspaces_deletion ON workspaces (deletion_at) WHERE deletion_at IS NOT NULL;

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '15', 'workspace deletion', 'SQL', 'V15__workspace_deletion.sql', 38309866, current_user, 0, true FROM flyway_schema_history;

COMMIT;
