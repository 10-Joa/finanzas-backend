-- Eliminar un espacio propio (ADR 0035). Solo añade: no cambia ningún dato.
ALTER TABLE workspaces ADD COLUMN deletion_at timestamptz;   -- cuándo se borra; NULL: su dueño no lo ha pedido
CREATE INDEX ix_workspaces_deletion ON workspaces (deletion_at) WHERE deletion_at IS NOT NULL;
