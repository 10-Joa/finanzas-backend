-- V2: cuentas, estados de cuenta de tarjeta y categorías
-- Patrón: cada tabla de negocio lleva workspace_id y UNIQUE (id, workspace_id) para poder
-- usar claves foráneas compuestas que impiden mezclar datos de espacios distintos.

CREATE TABLE accounts (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id    uuid          NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    name            text          NOT NULL,                    -- nombre libre
    type            text          NOT NULL CHECK (type IN ('CASH', 'BANK', 'SAVINGS', 'CREDIT_CARD')),
    currency        char(3)       NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    opening_balance numeric(14,2) NOT NULL DEFAULT 0,
    archived        boolean       NOT NULL DEFAULT false,
    payment_url     text,                                      -- acceso directo opcional al banco
    closing_day     smallint CHECK (closing_day BETWEEN 1 AND 31),
    due_day         smallint CHECK (due_day BETWEEN 1 AND 31),
    credit_limit    numeric(14,2) CHECK (credit_limit >= 0),
    created_at      timestamptz   NOT NULL DEFAULT now(),
    updated_at      timestamptz   NOT NULL DEFAULT now(),
    deleted_at      timestamptz,
    version         integer       NOT NULL DEFAULT 0,
    CONSTRAINT ux_accounts_id_ws UNIQUE (id, workspace_id),
    CONSTRAINT ck_accounts_card_fields CHECK (
        type = 'CREDIT_CARD' OR (closing_day IS NULL AND due_day IS NULL AND credit_limit IS NULL))
);
CREATE UNIQUE INDEX ux_accounts_name ON accounts (workspace_id, lower(name)) WHERE deleted_at IS NULL;

CREATE TABLE card_statements (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id     uuid          NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    account_id       uuid          NOT NULL,
    period           char(7)       NOT NULL CHECK (period ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    closing_date     date          NOT NULL,
    due_date         date          NOT NULL,
    statement_amount numeric(14,2) CHECK (statement_amount >= 0),
    minimum_payment  numeric(14,2) CHECK (minimum_payment >= 0),
    paid_at          timestamptz,
    created_at       timestamptz   NOT NULL DEFAULT now(),
    updated_at       timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT fk_statement_account FOREIGN KEY (account_id, workspace_id)
        REFERENCES accounts (id, workspace_id) ON DELETE CASCADE,
    CONSTRAINT ux_statement_period UNIQUE (account_id, period)
);

CREATE TABLE categories (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id uuid        NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    parent_id    uuid,
    name         text        NOT NULL,
    kind         text        NOT NULL CHECK (kind IN ('INCOME', 'EXPENSE')),
    archived     boolean     NOT NULL DEFAULT false,
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),
    deleted_at   timestamptz,
    CONSTRAINT ux_categories_id_ws UNIQUE (id, workspace_id),
    CONSTRAINT fk_category_parent FOREIGN KEY (parent_id, workspace_id)
        REFERENCES categories (id, workspace_id)
);
CREATE UNIQUE INDEX ux_categories_name ON categories (workspace_id, kind, lower(name), COALESCE(parent_id, '00000000-0000-0000-0000-000000000000'::uuid))
    WHERE deleted_at IS NULL;
