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
