-- Pasar un espacio a alguien de fuera (ADR 0037). Solo amplía: no cambia ningún dato.
ALTER TABLE invitations DROP CONSTRAINT invitations_role_check;
ALTER TABLE invitations ADD CONSTRAINT invitations_role_check CHECK (role IN ('OWNER', 'EDITOR', 'VIEWER'));

-- La persona elegida aún no es miembro: se sabrá quién es cuando acepte. Entonces new_owner_id dice quién y esto queda vacío.
ALTER TABLE account_deletion_spaces ADD COLUMN invitation_id uuid REFERENCES invitations (id) ON DELETE SET NULL;
CREATE INDEX ix_account_deletion_spaces_invitation ON account_deletion_spaces (invitation_id);
