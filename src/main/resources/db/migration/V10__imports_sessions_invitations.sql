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
