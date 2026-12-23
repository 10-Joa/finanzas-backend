-- V6: metas de ahorro, ficha, lugares, rubros y aportes. Todo opcional salvo el nombre.

CREATE TABLE assets (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id uuid        NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    kind         text        NOT NULL,                      -- ej. GOAL_COVER
    storage_key  text        NOT NULL,                      -- clave en el almacenamiento de archivos
    mime         text        NOT NULL,
    size_bytes   bigint      NOT NULL CHECK (size_bytes >= 0),
    created_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT ux_assets_id_ws UNIQUE (id, workspace_id)
);

CREATE TABLE savings_goals (
    id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id         uuid          NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    name                 text          NOT NULL,
    status               text          NOT NULL DEFAULT 'IDEA'
                         CHECK (status IN ('IDEA', 'ACTIVE', 'PAUSED', 'ACHIEVED', 'CANCELLED')),
    target_amount        numeric(14,2) CHECK (target_amount > 0),   -- si hay rubros se calcula como su suma
    currency             char(3)       NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    target_date          date,
    date_precision       text          CHECK (date_precision IN ('MONTH', 'DAY')),
    planned_monthly      numeric(14,2) CHECK (planned_monthly > 0),
    expected_return_rate numeric(7,4)  CHECK (expected_return_rate >= 0),
    linked_account_id    uuid,
    priority             smallint      NOT NULL DEFAULT 0,
    -- ficha (todo opcional)
    destination          text,
    duration_label       text,
    motivation_quote     text,
    cover_asset_id       uuid,
    notes                text,
    achieved_at          timestamptz,
    created_at           timestamptz   NOT NULL DEFAULT now(),
    updated_at           timestamptz   NOT NULL DEFAULT now(),
    deleted_at           timestamptz,
    version              integer       NOT NULL DEFAULT 0,
    CONSTRAINT ux_goals_id_ws UNIQUE (id, workspace_id),
    CONSTRAINT fk_goal_account FOREIGN KEY (linked_account_id, workspace_id) REFERENCES accounts (id, workspace_id),
    CONSTRAINT fk_goal_cover   FOREIGN KEY (cover_asset_id, workspace_id)    REFERENCES assets (id, workspace_id)
);
CREATE INDEX ix_goals_ws_status ON savings_goals (workspace_id, status) WHERE deleted_at IS NULL;

CREATE TABLE goal_places (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id   uuid          NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    goal_id        uuid          NOT NULL,
    name           text          NOT NULL,
    note           text,
    estimated_cost numeric(14,2) CHECK (estimated_cost >= 0),
    visited        boolean       NOT NULL DEFAULT false,
    sort_order     integer       NOT NULL DEFAULT 0,
    created_at     timestamptz   NOT NULL DEFAULT now(),
    updated_at     timestamptz   NOT NULL DEFAULT now(),
    deleted_at     timestamptz,
    CONSTRAINT fk_place_goal FOREIGN KEY (goal_id, workspace_id) REFERENCES savings_goals (id, workspace_id) ON DELETE CASCADE
);
CREATE INDEX ix_places_goal ON goal_places (goal_id);

CREATE TABLE goal_items (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id uuid          NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    goal_id      uuid          NOT NULL,
    name         text          NOT NULL,
    amount       numeric(14,2) NOT NULL CHECK (amount >= 0),
    sort_order   integer       NOT NULL DEFAULT 0,
    created_at   timestamptz   NOT NULL DEFAULT now(),
    updated_at   timestamptz   NOT NULL DEFAULT now(),
    deleted_at   timestamptz,
    CONSTRAINT fk_goalitem_goal FOREIGN KEY (goal_id, workspace_id) REFERENCES savings_goals (id, workspace_id) ON DELETE CASCADE
);
CREATE INDEX ix_goal_items_goal ON goal_items (goal_id);

CREATE TABLE savings_contributions (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id   uuid          NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    goal_id        uuid          NOT NULL,
    date           date          NOT NULL,
    amount         numeric(14,2) NOT NULL CHECK (amount <> 0),     -- positivo = aporte, negativo = retiro
    transaction_id uuid,                                           -- vínculo opcional a la transferencia real
    note           text,
    created_by     uuid          NOT NULL REFERENCES users (id),
    created_at     timestamptz   NOT NULL DEFAULT now(),
    deleted_at     timestamptz,
    CONSTRAINT fk_contrib_goal FOREIGN KEY (goal_id, workspace_id) REFERENCES savings_goals (id, workspace_id) ON DELETE CASCADE,
    CONSTRAINT fk_contrib_tx   FOREIGN KEY (transaction_id, workspace_id) REFERENCES transactions (id, workspace_id)
);
CREATE INDEX ix_contrib_goal_date ON savings_contributions (goal_id, date) WHERE deleted_at IS NULL;
