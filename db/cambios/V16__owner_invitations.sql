-- =====================================================================
-- Actualiza a mano una base que está en la V15: la deja en la V16. No hace falta si arrancas el backend.
-- Lo escribe db/generar.py a partir de la migración: no lo edites a mano.
-- =====================================================================
BEGIN;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '16') THEN
        RAISE EXCEPTION 'La V16 ya está aplicada en esta base';
    ELSIF NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '15') THEN
        RAISE EXCEPTION 'Antes de la V16 falta aplicar la V15';
    END IF;
END $$;

-- Pasar un espacio a alguien de fuera (ADR 0037). Solo amplía: no cambia ningún dato.
ALTER TABLE invitations DROP CONSTRAINT invitations_role_check;
ALTER TABLE invitations ADD CONSTRAINT invitations_role_check CHECK (role IN ('OWNER', 'EDITOR', 'VIEWER'));

-- La persona elegida aún no es miembro: se sabrá quién es cuando acepte. Entonces new_owner_id dice quién y esto queda vacío.
ALTER TABLE account_deletion_spaces ADD COLUMN invitation_id uuid REFERENCES invitations (id) ON DELETE SET NULL;
CREATE INDEX ix_account_deletion_spaces_invitation ON account_deletion_spaces (invitation_id);

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '16', 'owner invitations', 'SQL', 'V16__owner_invitations.sql', -1735180581, current_user, 0, true FROM flyway_schema_history;

COMMIT;
