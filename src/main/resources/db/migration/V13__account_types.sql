-- V13: tipos de cuenta propios de cada espacio, y el mismo nombre en cuentas de distinto tipo o moneda

CREATE TABLE account_types (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id uuid        NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    name         text        NOT NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),
    deleted_at   timestamptz,
    CONSTRAINT ux_account_types_id_ws UNIQUE (id, workspace_id)
);
CREATE UNIQUE INDEX ux_account_types_name ON account_types (workspace_id, lower(name)) WHERE deleted_at IS NULL;
CREATE TRIGGER trg_account_types_updated_at BEFORE UPDATE ON account_types
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

ALTER TABLE accounts ADD COLUMN custom_type_id uuid;
ALTER TABLE accounts ADD CONSTRAINT fk_accounts_custom_type
    FOREIGN KEY (custom_type_id, workspace_id) REFERENCES account_types (id, workspace_id);
CREATE INDEX ix_accounts_custom_type ON accounts (custom_type_id) WHERE custom_type_id IS NOT NULL;

-- «Banco» decía de quién es la cuenta, no qué clase de cuenta es: pasa a cuenta de ahorro
ALTER TABLE accounts DROP CONSTRAINT accounts_type_check;
UPDATE accounts SET type = 'SAVINGS' WHERE type = 'BANK';
ALTER TABLE accounts ADD CONSTRAINT ck_accounts_type CHECK (type IN ('CASH', 'SAVINGS', 'CREDIT_CARD', 'CUSTOM'));
ALTER TABLE accounts ADD CONSTRAINT ck_accounts_custom_type CHECK ((type = 'CUSTOM') = (custom_type_id IS NOT NULL));

DROP INDEX ux_accounts_name;
CREATE UNIQUE INDEX ux_accounts_name ON accounts (workspace_id, lower(name), type, currency, custom_type_id)
    NULLS NOT DISTINCT WHERE deleted_at IS NULL;
