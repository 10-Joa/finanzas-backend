-- V4: transacciones (núcleo) y tipos de cambio

CREATE TABLE transactions (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id    uuid          NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    date            date          NOT NULL,
    type            text          NOT NULL CHECK (type IN ('INCOME', 'EXPENSE', 'TRANSFER')),
    status          text          NOT NULL DEFAULT 'POSTED' CHECK (status IN ('POSTED', 'PLANNED')),
    amount          numeric(14,2) NOT NULL CHECK (amount > 0),     -- en la moneda de la cuenta
    account_id      uuid          NOT NULL,
    to_account_id   uuid,                                          -- solo TRANSFER
    to_amount       numeric(14,2) CHECK (to_amount > 0),           -- solo TRANSFER entre monedas
    exchange_rate   numeric(18,8) CHECK (exchange_rate > 0),       -- foto del cambio usado
    amount_base     numeric(14,2),                                 -- equivalente en moneda base
    category_id     uuid,
    note            text,
    project_id      uuid,
    project_item_id uuid,
    idempotency_key text,
    metadata        jsonb         NOT NULL DEFAULT '{}'::jsonb,
    created_by      uuid          NOT NULL REFERENCES users (id),
    created_at      timestamptz   NOT NULL DEFAULT now(),
    updated_at      timestamptz   NOT NULL DEFAULT now(),
    deleted_at      timestamptz,
    version         integer       NOT NULL DEFAULT 0,
    CONSTRAINT ux_transactions_id_ws UNIQUE (id, workspace_id),
    CONSTRAINT fk_tx_account      FOREIGN KEY (account_id, workspace_id)      REFERENCES accounts (id, workspace_id),
    CONSTRAINT fk_tx_to_account   FOREIGN KEY (to_account_id, workspace_id)   REFERENCES accounts (id, workspace_id),
    CONSTRAINT fk_tx_category     FOREIGN KEY (category_id, workspace_id)     REFERENCES categories (id, workspace_id),
    CONSTRAINT fk_tx_project      FOREIGN KEY (project_id, workspace_id)      REFERENCES projects (id, workspace_id),
    CONSTRAINT fk_tx_project_item FOREIGN KEY (project_item_id, workspace_id) REFERENCES project_items (id, workspace_id),
    CONSTRAINT ck_tx_shape CHECK (
        (type = 'TRANSFER' AND to_account_id IS NOT NULL AND to_account_id <> account_id AND category_id IS NULL)
        OR
        (type <> 'TRANSFER' AND to_account_id IS NULL AND to_amount IS NULL AND category_id IS NOT NULL)),
    CONSTRAINT ck_tx_project_item CHECK (project_item_id IS NULL OR project_id IS NOT NULL),
    CONSTRAINT ck_tx_fx CHECK ((exchange_rate IS NULL) = (amount_base IS NULL))
);
CREATE INDEX ix_tx_ws_date     ON transactions (workspace_id, date) WHERE deleted_at IS NULL;
CREATE INDEX ix_tx_ws_account  ON transactions (workspace_id, account_id, date) WHERE deleted_at IS NULL;
CREATE INDEX ix_tx_ws_category ON transactions (workspace_id, category_id, date) WHERE deleted_at IS NULL;
CREATE INDEX ix_tx_project     ON transactions (project_id) WHERE project_id IS NOT NULL AND deleted_at IS NULL;
CREATE INDEX ix_tx_project_item ON transactions (project_item_id) WHERE project_item_id IS NOT NULL AND deleted_at IS NULL;
CREATE INDEX ix_tx_planned     ON transactions (workspace_id, date) WHERE status = 'PLANNED' AND deleted_at IS NULL;
CREATE UNIQUE INDEX ux_tx_idempotency ON transactions (workspace_id, idempotency_key) WHERE idempotency_key IS NOT NULL;

CREATE TABLE exchange_rates (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id  uuid          NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    from_currency char(3)       NOT NULL CHECK (from_currency ~ '^[A-Z]{3}$'),
    to_currency   char(3)       NOT NULL CHECK (to_currency ~ '^[A-Z]{3}$'),
    date          date          NOT NULL,
    rate          numeric(18,8) NOT NULL CHECK (rate > 0),
    source        text          NOT NULL DEFAULT 'MANUAL' CHECK (source IN ('MANUAL', 'API')),
    created_at    timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT ck_rates_pair CHECK (from_currency <> to_currency),
    CONSTRAINT ux_rates UNIQUE (workspace_id, from_currency, to_currency, date, source)
);
