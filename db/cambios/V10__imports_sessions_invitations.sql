-- =====================================================================
-- Actualiza a mano una base que está en la V9: la deja en la V10. No hace falta si arrancas el backend.
-- Lo escribe db/generar.py a partir de la migración: no lo edites a mano.
-- =====================================================================
BEGIN;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '10') THEN
        RAISE EXCEPTION 'La V10 ya está aplicada en esta base';
    ELSIF NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '9') THEN
        RAISE EXCEPTION 'Antes de la V10 falta aplicar la V9';
    END IF;
END $$;

-- V10: orden de las filas importadas, historial, datos de las sesiones y una sola invitación abierta por correo

ALTER TABLE import_rows ADD COLUMN row_index integer NOT NULL;
CREATE UNIQUE INDEX ux_import_rows_index ON import_rows (batch_id, row_index);
DROP INDEX ix_import_rows_batch;

-- El historial se lista por id, que es su orden de llegada
CREATE INDEX ix_audit_ws_id ON audit_log (workspace_id, id DESC);
DROP INDEX ix_audit_ws_at;

-- Cada renovación crea un refresh token nuevo: la sesión conserva la fecha en que se inició
ALTER TABLE refresh_tokens ADD COLUMN session_started_at timestamptz;
ALTER TABLE refresh_tokens ADD COLUMN device text;
UPDATE refresh_tokens SET session_started_at = created_at;
ALTER TABLE refresh_tokens ALTER COLUMN session_started_at SET NOT NULL;
ALTER TABLE refresh_tokens ALTER COLUMN session_started_at SET DEFAULT now();

-- Dos invitaciones a la vez al mismo correo: la segunda choca con el índice. Antes se cierran las que lo impedirían:
-- las vencidas y, si un correo tiene varias abiertas, todas menos la más reciente
UPDATE invitations SET revoked_at = now()
WHERE accepted_at IS NULL AND revoked_at IS NULL AND expires_at <= now();
UPDATE invitations i SET revoked_at = now()
WHERE i.accepted_at IS NULL AND i.revoked_at IS NULL
  AND EXISTS (SELECT 1 FROM invitations n
              WHERE n.workspace_id = i.workspace_id AND lower(n.email) = lower(i.email)
                AND n.accepted_at IS NULL AND n.revoked_at IS NULL
                AND (n.created_at, n.id) > (i.created_at, i.id));
CREATE UNIQUE INDEX ux_invitations_open ON invitations (workspace_id, lower(email))
    WHERE accepted_at IS NULL AND revoked_at IS NULL;

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '10', 'imports sessions invitations', 'SQL', 'V10__imports_sessions_invitations.sql', 1604257076, current_user, 0, true FROM flyway_schema_history;

COMMIT;
