-- V9: contenido de las fotos. Va aparte de assets para no leer los bytes al consultar sus datos.
-- storage_key queda libre para un almacenamiento externo; null = el contenido está en asset_contents.

CREATE TABLE asset_contents (
    asset_id     uuid PRIMARY KEY,
    workspace_id uuid  NOT NULL,
    content      bytea NOT NULL,
    CONSTRAINT fk_asset_content FOREIGN KEY (asset_id, workspace_id) REFERENCES assets (id, workspace_id) ON DELETE CASCADE
);

ALTER TABLE assets ALTER COLUMN storage_key DROP NOT NULL;
