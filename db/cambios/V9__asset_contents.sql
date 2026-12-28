-- Solo para bases creadas ANTES del paso 9B; las nuevas ya lo traen en finanzas-schema.sql.
-- No borra ni cambia datos, y se puede ejecutar más de una vez.
--   docker cp db/cambios/V9__asset_contents.sql finanzas-postgres:/tmp/V9.sql
--   docker exec finanzas-postgres psql -U finanzas -d finanzas -v ON_ERROR_STOP=1 -f /tmp/V9.sql
BEGIN;

-- V9: contenido de las fotos. Va aparte de assets para no leer los bytes al consultar sus datos.
-- storage_key queda libre para un almacenamiento externo; null = el contenido está en asset_contents.

CREATE TABLE IF NOT EXISTS asset_contents (
    asset_id     uuid PRIMARY KEY,
    workspace_id uuid  NOT NULL,
    content      bytea NOT NULL,
    CONSTRAINT fk_asset_content FOREIGN KEY (asset_id, workspace_id) REFERENCES assets (id, workspace_id) ON DELETE CASCADE
);

ALTER TABLE assets ALTER COLUMN storage_key DROP NOT NULL;

COMMIT;
