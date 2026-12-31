-- =====================================================================
-- finanzas-schema.sql : crea TODA la base de Finanzas Personales, de la V1 a la V22, sin arrancar el backend.
-- Lo escribe db/generar.py a partir de las migraciones: no lo edites a mano.
--
-- Necesita una base vacía. Cómo crearla y ejecutar esto, paso a paso: db/README.md
-- Es todo o nada: si algo falla, no queda nada a medias.
-- =====================================================================
BEGIN;

-- Qué versiones tiene esta base. El backend la lee al arrancar y así no repite lo que ya está
CREATE TABLE flyway_schema_history (
    installed_rank integer       NOT NULL,
    version        varchar(50),
    description    varchar(200)  NOT NULL,
    type           varchar(20)   NOT NULL,
    script         varchar(1000) NOT NULL,
    checksum       integer,
    installed_by   varchar(100)  NOT NULL,
    installed_on   timestamp     NOT NULL DEFAULT now(),
    execution_time integer       NOT NULL,
    success        boolean       NOT NULL
);
ALTER TABLE flyway_schema_history ADD CONSTRAINT flyway_schema_history_pk PRIMARY KEY (installed_rank);
CREATE INDEX flyway_schema_history_s_idx ON flyway_schema_history (success);


-- ---------------------------------------------------------------------
-- V1__identity.sql
-- ---------------------------------------------------------------------
-- V1: identidad, espacios (workspaces), roles, invitaciones y recuperación de contraseña

CREATE TABLE users (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    email         text        NOT NULL,
    password_hash text        NOT NULL,
    name          text        NOT NULL,
    locale        text        NOT NULL DEFAULT 'es-PE',
    disabled_at   timestamptz,
    created_at    timestamptz NOT NULL DEFAULT now(),
    updated_at    timestamptz NOT NULL DEFAULT now(),
    version       integer     NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX ux_users_email ON users (lower(email));

CREATE TABLE workspaces (
    id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name                 text        NOT NULL,
    base_currency        char(3)     NOT NULL CHECK (base_currency ~ '^[A-Z]{3}$'),
    timezone             text        NOT NULL,                       -- IANA, ej. America/Lima
    week_starts_on       text        NOT NULL DEFAULT 'MONDAY'
                         CHECK (week_starts_on IN ('MONDAY', 'SUNDAY')),
    card_accounting_mode text        NOT NULL DEFAULT 'ON_PAYMENT'
                         CHECK (card_accounting_mode IN ('ON_PAYMENT', 'ON_PURCHASE')),
    enabled_modules      text[]      NOT NULL DEFAULT ARRAY['INSTALLMENTS','SAVINGS','PROJECTS','REPORTS']::text[]
                         CHECK (enabled_modules <@ ARRAY['INSTALLMENTS','SAVINGS','PROJECTS','REPORTS']::text[]),
    created_at           timestamptz NOT NULL DEFAULT now(),
    updated_at           timestamptz NOT NULL DEFAULT now(),
    deleted_at           timestamptz,
    version              integer     NOT NULL DEFAULT 0
);

CREATE TABLE memberships (
    user_id      uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    workspace_id uuid        NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    role         text        NOT NULL CHECK (role IN ('OWNER', 'EDITOR', 'VIEWER')),
    created_at   timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, workspace_id)
);
CREATE INDEX ix_memberships_workspace ON memberships (workspace_id);
-- un espacio tiene exactamente un dueño
CREATE UNIQUE INDEX ux_memberships_one_owner ON memberships (workspace_id) WHERE role = 'OWNER';

CREATE TABLE refresh_tokens (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash  text        NOT NULL,
    expires_at  timestamptz NOT NULL,
    revoked_at  timestamptz,
    replaced_by uuid,
    created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_refresh_tokens_hash ON refresh_tokens (token_hash);
CREATE INDEX ix_refresh_tokens_user ON refresh_tokens (user_id);

CREATE TABLE invitations (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id uuid        NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    email        text        NOT NULL,
    role         text        NOT NULL CHECK (role IN ('EDITOR', 'VIEWER')),
    token_hash   text        NOT NULL,
    expires_at   timestamptz NOT NULL,
    accepted_at  timestamptz,
    revoked_at   timestamptz,
    invited_by   uuid        NOT NULL REFERENCES users (id),
    created_at   timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_invitations_token ON invitations (token_hash);
CREATE INDEX ix_invitations_workspace ON invitations (workspace_id);
CREATE INDEX ix_invitations_email ON invitations (lower(email));

CREATE TABLE password_reset_tokens (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash text        NOT NULL,
    expires_at timestamptz NOT NULL,
    used_at    timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_password_reset_hash ON password_reset_tokens (token_hash);

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '1', 'identity', 'SQL', 'V1__identity.sql', 578647892, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V2__ledger_accounts_categories.sql
-- ---------------------------------------------------------------------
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

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '2', 'ledger accounts categories', 'SQL', 'V2__ledger_accounts_categories.sql', -1830770914, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V3__projects.sql
-- ---------------------------------------------------------------------
-- V3: proyectos (antes "obras"), áreas y trabajos. Todo el detalle es opcional salvo el nombre.

CREATE TABLE projects (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id uuid          NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    name         text          NOT NULL,
    status       text          NOT NULL DEFAULT 'IDEA'
                 CHECK (status IN ('IDEA', 'PLANNED', 'IN_PROGRESS', 'DONE', 'CANCELLED')),
    budget_total numeric(14,2) CHECK (budget_total >= 0),     -- estimado global manual (opcional)
    location     text,
    responsible  text,                                         -- responsable o proveedor (opcional, genérico)
    start_date   date,
    end_date     date,
    note         text,
    created_at   timestamptz   NOT NULL DEFAULT now(),
    updated_at   timestamptz   NOT NULL DEFAULT now(),
    deleted_at   timestamptz,
    version      integer       NOT NULL DEFAULT 0,
    CONSTRAINT ux_projects_id_ws UNIQUE (id, workspace_id),
    CONSTRAINT ck_projects_dates CHECK (end_date IS NULL OR start_date IS NULL OR end_date >= start_date)
);
CREATE INDEX ix_projects_ws_status ON projects (workspace_id, status) WHERE deleted_at IS NULL;

CREATE TABLE project_areas (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id uuid        NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    project_id   uuid        NOT NULL,
    name         text        NOT NULL,
    sort_order   integer     NOT NULL DEFAULT 0,
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),
    deleted_at   timestamptz,
    CONSTRAINT ux_project_areas_id_ws UNIQUE (id, workspace_id),
    CONSTRAINT fk_area_project FOREIGN KEY (project_id, workspace_id)
        REFERENCES projects (id, workspace_id) ON DELETE CASCADE
);
CREATE INDEX ix_project_areas_project ON project_areas (project_id);

CREATE TABLE project_items (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id  uuid          NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    project_id    uuid          NOT NULL,
    area_id       uuid,
    name          text          NOT NULL,
    budget_amount numeric(14,2) NOT NULL DEFAULT 0 CHECK (budget_amount >= 0),
    start_date    date,
    end_date      date,
    sort_order    integer       NOT NULL DEFAULT 0,
    created_at    timestamptz   NOT NULL DEFAULT now(),
    updated_at    timestamptz   NOT NULL DEFAULT now(),
    deleted_at    timestamptz,
    CONSTRAINT ux_project_items_id_ws UNIQUE (id, workspace_id),
    CONSTRAINT fk_item_project FOREIGN KEY (project_id, workspace_id)
        REFERENCES projects (id, workspace_id) ON DELETE CASCADE,
    CONSTRAINT fk_item_area FOREIGN KEY (area_id, workspace_id)
        REFERENCES project_areas (id, workspace_id),
    CONSTRAINT ck_items_dates CHECK (end_date IS NULL OR start_date IS NULL OR end_date >= start_date)
);
CREATE INDEX ix_project_items_project ON project_items (project_id);

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '3', 'projects', 'SQL', 'V3__projects.sql', 1707980749, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V4__transactions.sql
-- ---------------------------------------------------------------------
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

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '4', 'transactions', 'SQL', 'V4__transactions.sql', 1718213832, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V5__recurring_installments.sql
-- ---------------------------------------------------------------------
-- V5: gastos recurrentes y compras en cuotas

CREATE TABLE recurring_rules (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id uuid          NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    name         text          NOT NULL,
    type         text          NOT NULL CHECK (type IN ('INCOME', 'EXPENSE')),
    amount       numeric(14,2) NOT NULL CHECK (amount > 0),
    is_estimated boolean       NOT NULL DEFAULT false,      -- si es estimado nace PLANNED
    account_id   uuid          NOT NULL,
    category_id  uuid          NOT NULL,
    day_of_month smallint      NOT NULL CHECK (day_of_month BETWEEN 1 AND 31),
    start_date   date          NOT NULL,
    end_date     date,
    active       boolean       NOT NULL DEFAULT true,
    next_run     date,
    created_at   timestamptz   NOT NULL DEFAULT now(),
    updated_at   timestamptz   NOT NULL DEFAULT now(),
    deleted_at   timestamptz,
    version      integer       NOT NULL DEFAULT 0,
    CONSTRAINT fk_rule_account  FOREIGN KEY (account_id, workspace_id)  REFERENCES accounts (id, workspace_id),
    CONSTRAINT fk_rule_category FOREIGN KEY (category_id, workspace_id) REFERENCES categories (id, workspace_id),
    CONSTRAINT ck_rule_dates CHECK (end_date IS NULL OR end_date >= start_date)
);
CREATE INDEX ix_rules_next_run ON recurring_rules (next_run) WHERE active AND deleted_at IS NULL;

CREATE TABLE installment_plans (
    id                      uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id            uuid          NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    card_account_id         uuid          NOT NULL,
    description             text          NOT NULL,
    purchase_transaction_id uuid,
    principal_amount        numeric(14,2) NOT NULL CHECK (principal_amount > 0),
    installments_count      smallint      NOT NULL CHECK (installments_count > 0),
    interest_type           text          NOT NULL DEFAULT 'NONE' CHECK (interest_type IN ('NONE', 'RATE')),
    annual_rate             numeric(7,4)  CHECK (annual_rate >= 0),
    first_due_date          date          NOT NULL,
    status                  text          NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'DONE')),
    created_at              timestamptz   NOT NULL DEFAULT now(),
    updated_at              timestamptz   NOT NULL DEFAULT now(),
    deleted_at              timestamptz,
    version                 integer       NOT NULL DEFAULT 0,
    CONSTRAINT ux_plans_id_ws UNIQUE (id, workspace_id),
    CONSTRAINT fk_plan_card FOREIGN KEY (card_account_id, workspace_id) REFERENCES accounts (id, workspace_id),
    CONSTRAINT fk_plan_purchase FOREIGN KEY (purchase_transaction_id, workspace_id) REFERENCES transactions (id, workspace_id),
    CONSTRAINT ck_plan_rate CHECK (interest_type = 'NONE' OR annual_rate IS NOT NULL)
);
CREATE INDEX ix_plans_ws_status ON installment_plans (workspace_id, status) WHERE deleted_at IS NULL;

CREATE TABLE installments (
    id                     uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id           uuid          NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    plan_id                uuid          NOT NULL,
    number                 smallint      NOT NULL CHECK (number > 0),
    due_date               date          NOT NULL,
    estimated_amount       numeric(14,2) NOT NULL CHECK (estimated_amount >= 0),
    actual_amount          numeric(14,2) CHECK (actual_amount >= 0),
    payment_transaction_id uuid,
    status                 text          NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PAID', 'SKIPPED')),
    created_at             timestamptz   NOT NULL DEFAULT now(),
    updated_at             timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT fk_inst_plan FOREIGN KEY (plan_id, workspace_id)
        REFERENCES installment_plans (id, workspace_id) ON DELETE CASCADE,
    CONSTRAINT fk_inst_payment FOREIGN KEY (payment_transaction_id, workspace_id)
        REFERENCES transactions (id, workspace_id),
    CONSTRAINT ux_inst_number UNIQUE (plan_id, number)
);
CREATE INDEX ix_inst_due ON installments (workspace_id, due_date) WHERE status = 'PENDING';

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '5', 'recurring installments', 'SQL', 'V5__recurring_installments.sql', -89146584, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V6__savings.sql
-- ---------------------------------------------------------------------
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

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '6', 'savings', 'SQL', 'V6__savings.sql', 1327312158, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V7__budgets_imports_audit.sql
-- ---------------------------------------------------------------------
-- V7: presupuestos por categoría, importaciones y auditoría

CREATE TABLE budgets (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id uuid          NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    category_id  uuid          NOT NULL,
    month        date          NOT NULL CHECK (date_part('day', month) = 1),   -- primer día del mes
    limit_amount numeric(14,2) NOT NULL CHECK (limit_amount >= 0),
    created_at   timestamptz   NOT NULL DEFAULT now(),
    updated_at   timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT fk_budget_category FOREIGN KEY (category_id, workspace_id) REFERENCES categories (id, workspace_id),
    CONSTRAINT ux_budget UNIQUE (workspace_id, category_id, month)
);

CREATE TABLE import_batches (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id uuid        NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    status       text        NOT NULL DEFAULT 'UPLOADED'
                 CHECK (status IN ('UPLOADED', 'PREVIEWED', 'CONFIRMED', 'UNDONE', 'FAILED')),
    file_name    text        NOT NULL,
    created_by   uuid        NOT NULL REFERENCES users (id),
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT ux_batches_id_ws UNIQUE (id, workspace_id)
);

CREATE TABLE import_rows (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id   uuid  NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    batch_id       uuid  NOT NULL,
    raw_data       jsonb NOT NULL,
    status         text  NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'OK', 'DUPLICATE', 'ERROR', 'IMPORTED')),
    error          text,
    transaction_id uuid,
    CONSTRAINT fk_row_batch FOREIGN KEY (batch_id, workspace_id) REFERENCES import_batches (id, workspace_id) ON DELETE CASCADE,
    CONSTRAINT fk_row_tx    FOREIGN KEY (transaction_id, workspace_id) REFERENCES transactions (id, workspace_id)
);
CREATE INDEX ix_import_rows_batch ON import_rows (batch_id);

CREATE TABLE audit_log (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workspace_id uuid        NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    user_id      uuid        REFERENCES users (id),
    entity       text        NOT NULL,
    entity_id    uuid,
    action       text        NOT NULL,
    changes      jsonb,
    request_id   uuid,                           -- X-Request-Id: une la auditoría con los logs
    at           timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_ws_at ON audit_log (workspace_id, at DESC);
CREATE INDEX ix_audit_entity ON audit_log (workspace_id, entity, entity_id);
CREATE INDEX ix_audit_request ON audit_log (workspace_id, request_id) WHERE request_id IS NOT NULL;

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '7', 'budgets imports audit', 'SQL', 'V7__budgets_imports_audit.sql', -1651570869, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V8__updated_at_triggers.sql
-- ---------------------------------------------------------------------
-- V8: mantiene updated_at automáticamente en todas las tablas que lo tienen

CREATE OR REPLACE FUNCTION set_updated_at() RETURNS trigger AS $$
BEGIN
    NEW.updated_at = now();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DO $$
DECLARE t record;
BEGIN
    FOR t IN
        SELECT c.table_name
        FROM information_schema.columns c
        JOIN information_schema.tables tb
          ON tb.table_schema = c.table_schema AND tb.table_name = c.table_name AND tb.table_type = 'BASE TABLE'
        WHERE c.table_schema = current_schema() AND c.column_name = 'updated_at'
          AND c.table_name <> 'flyway_schema_history'
    LOOP
        EXECUTE format('CREATE TRIGGER trg_%I_updated_at BEFORE UPDATE ON %I
                        FOR EACH ROW EXECUTE FUNCTION set_updated_at()', t.table_name, t.table_name);
    END LOOP;
END $$;

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '8', 'updated at triggers', 'SQL', 'V8__updated_at_triggers.sql', 1630030791, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V9__asset_contents.sql
-- ---------------------------------------------------------------------
-- V9: contenido de las fotos. Va aparte de assets para no leer los bytes al consultar sus datos.
-- storage_key queda libre para un almacenamiento externo; null = el contenido está en asset_contents.

CREATE TABLE asset_contents (
    asset_id     uuid PRIMARY KEY,
    workspace_id uuid  NOT NULL,
    content      bytea NOT NULL,
    CONSTRAINT fk_asset_content FOREIGN KEY (asset_id, workspace_id) REFERENCES assets (id, workspace_id) ON DELETE CASCADE
);

ALTER TABLE assets ALTER COLUMN storage_key DROP NOT NULL;

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '9', 'asset contents', 'SQL', 'V9__asset_contents.sql', -483835481, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V10__imports_sessions_invitations.sql
-- ---------------------------------------------------------------------
-- V10: orden de las filas importadas, historial, datos de las sesiones y una sola invitación abierta por correo

ALTER TABLE import_rows ADD COLUMN row_index integer NOT NULL;
CREATE UNIQUE INDEX ux_import_rows_index ON import_rows (batch_id, row_index);
DROP INDEX ix_import_rows_batch;

-- El historial se lista por id, que es su orden de llegada
CREATE INDEX ix_audit_ws_id ON audit_log (workspace_id, id DESC);
DROP INDEX ix_audit_ws_at;

-- Cada renovación crea un refresh token nuevo: la sesión conserva la fecha en que se inició
ALTER TABLE refresh_tokens ADD COLUMN session_started_at timestamptz;
ALTER TABLE refresh_tokens ADD COLUMN device text;
UPDATE refresh_tokens SET session_started_at = created_at;
ALTER TABLE refresh_tokens ALTER COLUMN session_started_at SET NOT NULL;
ALTER TABLE refresh_tokens ALTER COLUMN session_started_at SET DEFAULT now();

-- Dos invitaciones a la vez al mismo correo: la segunda choca con el índice. Antes se cierran las que lo impedirían:
-- las vencidas y, si un correo tiene varias abiertas, todas menos la más reciente
UPDATE invitations SET revoked_at = now()
WHERE accepted_at IS NULL AND revoked_at IS NULL AND expires_at <= now();
UPDATE invitations i SET revoked_at = now()
WHERE i.accepted_at IS NULL AND i.revoked_at IS NULL
  AND EXISTS (SELECT 1 FROM invitations n
              WHERE n.workspace_id = i.workspace_id AND lower(n.email) = lower(i.email)
                AND n.accepted_at IS NULL AND n.revoked_at IS NULL
                AND (n.created_at, n.id) > (i.created_at, i.id));
CREATE UNIQUE INDEX ux_invitations_open ON invitations (workspace_id, lower(email))
    WHERE accepted_at IS NULL AND revoked_at IS NULL;

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '10', 'imports sessions invitations', 'SQL', 'V10__imports_sessions_invitations.sql', 1604257076, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V11__reference_indexes.sql
-- ---------------------------------------------------------------------
-- Columnas que se consultan al editar, borrar o restaurar un movimiento y al calcular el saldo de una cuenta de destino.
CREATE INDEX ix_tx_to_account ON transactions (workspace_id, to_account_id, date) WHERE to_account_id IS NOT NULL AND deleted_at IS NULL;
CREATE INDEX ix_inst_payment ON installments (payment_transaction_id) WHERE payment_transaction_id IS NOT NULL;
CREATE INDEX ix_plans_purchase ON installment_plans (purchase_transaction_id) WHERE purchase_transaction_id IS NOT NULL;
CREATE INDEX ix_contrib_transaction ON savings_contributions (transaction_id) WHERE transaction_id IS NOT NULL;

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '11', 'reference indexes', 'SQL', 'V11__reference_indexes.sql', -1489843365, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V12__email_verification.sql
-- ---------------------------------------------------------------------
-- Confirmar que el correo es de quien se registra. Las cuentas que ya existían quedan confirmadas.
ALTER TABLE users ADD COLUMN email_verified_at timestamptz;
UPDATE users SET email_verified_at = created_at;

CREATE TABLE email_verification_tokens (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash text        NOT NULL,
    expires_at timestamptz NOT NULL,
    used_at    timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_email_verification_hash ON email_verification_tokens (token_hash);
CREATE INDEX ix_email_verification_user ON email_verification_tokens (user_id);

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '12', 'email verification', 'SQL', 'V12__email_verification.sql', -1942413, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V13__account_types.sql
-- ---------------------------------------------------------------------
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

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '13', 'account types', 'SQL', 'V13__account_types.sql', -1971674782, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V14__account_deletion.sql
-- ---------------------------------------------------------------------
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

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '14', 'account deletion', 'SQL', 'V14__account_deletion.sql', -48314436, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V15__workspace_deletion.sql
-- ---------------------------------------------------------------------
-- Eliminar un espacio propio (ADR 0035). Solo añade: no cambia ningún dato.
ALTER TABLE workspaces ADD COLUMN deletion_at timestamptz;   -- cuándo se borra; NULL: su dueño no lo ha pedido
CREATE INDEX ix_workspaces_deletion ON workspaces (deletion_at) WHERE deletion_at IS NOT NULL;

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '15', 'workspace deletion', 'SQL', 'V15__workspace_deletion.sql', 38309866, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V16__owner_invitations.sql
-- ---------------------------------------------------------------------
-- Pasar un espacio a alguien de fuera (ADR 0037). Solo amplía: no cambia ningún dato.
ALTER TABLE invitations DROP CONSTRAINT invitations_role_check;
ALTER TABLE invitations ADD CONSTRAINT invitations_role_check CHECK (role IN ('OWNER', 'EDITOR', 'VIEWER'));

-- La persona elegida aún no es miembro: se sabrá quién es cuando acepte. Entonces new_owner_id dice quién y esto queda vacío.
ALTER TABLE account_deletion_spaces ADD COLUMN invitation_id uuid REFERENCES invitations (id) ON DELETE SET NULL;
CREATE INDEX ix_account_deletion_spaces_invitation ON account_deletion_spaces (invitation_id);

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '16', 'owner invitations', 'SQL', 'V16__owner_invitations.sql', -1735180581, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V17__installment_interest.sql
-- ---------------------------------------------------------------------
-- Marcar una cuota como pagada sin un pago propio (ADR 0039). Solo amplía: no cambia ningún dato.
-- El interés que el banco cargó a la tarjeta con esa cuota: si la cuota vuelve a pendiente, se borra.
ALTER TABLE installments ADD COLUMN interest_transaction_id uuid;
ALTER TABLE installments ADD CONSTRAINT fk_inst_interest FOREIGN KEY (interest_transaction_id, workspace_id)
    REFERENCES transactions (id, workspace_id);
CREATE INDEX ix_inst_interest ON installments (interest_transaction_id) WHERE interest_transaction_id IS NOT NULL;

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '17', 'installment interest', 'SQL', 'V17__installment_interest.sql', -255234329, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V18__accent_color.sql
-- ---------------------------------------------------------------------
-- El color de la app que eligió la persona (ADR 0040). Solo añade: quien ya tenía cuenta sigue en verde.
ALTER TABLE users ADD COLUMN accent_color text NOT NULL DEFAULT 'GREEN'
    CHECK (accent_color IN ('GREEN', 'TEAL', 'BLUE', 'INDIGO', 'PURPLE', 'PINK', 'TERRACOTTA', 'GRAPHITE'));

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '18', 'accent color', 'SQL', 'V18__accent_color.sql', -1724406173, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V19__installments_limit_and_deletion_reminder.sql
-- ---------------------------------------------------------------------
-- Un plan tiene de 1 a 120 cuotas (ADR 0043): el API ya lo exigía y ahora también la base, por si el dato llega por otro lado.
ALTER TABLE installment_plans ADD CONSTRAINT ck_installment_plans_count CHECK (installments_count BETWEEN 1 AND 120);

-- Cuándo se le recordó que su cuenta se va a eliminar, para no repetir el aviso.
ALTER TABLE users ADD COLUMN deletion_reminded_at timestamptz;

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '19', 'installments limit and deletion reminder', 'SQL', 'V19__installments_limit_and_deletion_reminder.sql', -924527689, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V20__usage_counters_and_goal_photos.sql
-- ---------------------------------------------------------------------
-- Lo usado de los límites diarios (correos, cargas de copias): sin esto, cada reinicio del servidor los pondría a cero.
CREATE TABLE usage_counters (
    limiter      varchar(40)  NOT NULL,
    key_hash     varchar(64)  NOT NULL,   -- nunca el correo ni la dirección IP: solo su huella
    window_start timestamptz  NOT NULL,
    uses         integer      NOT NULL,
    PRIMARY KEY (limiter, key_hash)
);

-- Las fotos de metas ya borradas, que no se ven en ningún sitio y ocupan espacio. Desde ahora se van con la meta.
WITH gone AS (
    UPDATE savings_goals SET cover_asset_id = NULL
    WHERE deleted_at IS NOT NULL AND cover_asset_id IS NOT NULL
    RETURNING id
)
SELECT count(*) FROM gone;
DELETE FROM assets a WHERE a.kind = 'GOAL_COVER' AND NOT EXISTS (SELECT 1 FROM savings_goals g WHERE g.cover_asset_id = a.id);

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '20', 'usage counters and goal photos', 'SQL', 'V20__usage_counters_and_goal_photos.sql', -1272407297, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V21__weekly_rules.sql
-- ---------------------------------------------------------------------
-- Fijos semanales: cada regla toca un día del mes o un día de la semana (1 = lunes … 7 = domingo).
ALTER TABLE recurring_rules
    ALTER COLUMN day_of_month DROP NOT NULL,
    ADD COLUMN day_of_week smallint CHECK (day_of_week BETWEEN 1 AND 7),
    ADD CONSTRAINT ck_rule_schedule CHECK ((day_of_month IS NULL) <> (day_of_week IS NULL));

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '21', 'weekly rules', 'SQL', 'V21__weekly_rules.sql', 1386879152, current_user, 0, true FROM flyway_schema_history;


-- ---------------------------------------------------------------------
-- V22__card_extra_currency.sql
-- ---------------------------------------------------------------------
-- Una tarjeta puede tener deuda en dos monedas. La segunda es otra cuenta, unida a la principal: así cada movimiento sigue
-- en la moneda de su cuenta. El corte, el pago y el límite son los de la principal.
ALTER TABLE accounts
    ADD COLUMN main_card_id uuid,
    ADD CONSTRAINT fk_accounts_main_card FOREIGN KEY (main_card_id, workspace_id) REFERENCES accounts (id, workspace_id),
    ADD CONSTRAINT ck_accounts_main_card CHECK (main_card_id IS NULL
        OR (type = 'CREDIT_CARD' AND main_card_id <> id AND closing_day IS NULL AND due_day IS NULL AND credit_limit IS NULL));
CREATE UNIQUE INDEX ux_accounts_main_card ON accounts (main_card_id) WHERE deleted_at IS NULL AND main_card_id IS NOT NULL;

-- Lo que cobra el banco de verdad: la parte en la segunda moneda y el total, en la moneda de la tarjeta
ALTER TABLE card_statements
    ADD COLUMN extra_amount numeric(14,2) CHECK (extra_amount >= 0),
    ADD COLUMN total_amount numeric(14,2) CHECK (total_amount >= 0);

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '22', 'card extra currency', 'SQL', 'V22__card_extra_currency.sql', 1774210199, current_user, 0, true FROM flyway_schema_history;

COMMIT;
