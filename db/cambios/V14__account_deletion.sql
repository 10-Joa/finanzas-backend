-- =====================================================================
-- Actualiza a mano una base que está en la V13: la deja en la V14. No hace falta si arrancas el backend.
-- Lo escribe db/generar.py a partir de la migración: no lo edites a mano.
-- =====================================================================
BEGIN;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '14') THEN
        RAISE EXCEPTION 'La V14 ya está aplicada en esta base';
    ELSIF NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '13') THEN
        RAISE EXCEPTION 'Antes de la V14 falta aplicar la V13';
    END IF;
END $$;

-- Eliminar la propia cuenta (ADR 0034). Solo añade: no cambia ningún dato.
ALTER TABLE users ADD COLUMN deletion_at timestamptz;   -- cuándo se elimina; NULL: no lo ha pedido
CREATE INDEX ix_users_deletion ON users (deletion_at) WHERE deletion_at IS NOT NULL;

-- Qué decidió la persona para cada espacio suyo con más miembros. Sin new_owner_id se borra para todos.
CREATE TABLE account_deletion_spaces (
    workspace_id uuid PRIMARY KEY REFERENCES workspaces (id) ON DELETE CASCADE,
    user_id      uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    new_owner_id uuid REFERENCES users (id) ON DELETE CASCADE
);
CREATE INDEX ix_account_deletion_spaces_user ON account_deletion_spaces (user_id);
CREATE INDEX ix_account_deletion_spaces_new_owner ON account_deletion_spaces (new_owner_id);

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '14', 'account deletion', 'SQL', 'V14__account_deletion.sql', -48314436, current_user, 0, true FROM flyway_schema_history;

COMMIT;
