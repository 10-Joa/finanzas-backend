-- =====================================================================
-- finanzas-schema.sql : crea TODAS las tablas de Finanzas Personales (27 tablas)
-- Equivale a las migraciones V1 a V9 de finanzas-api, en un solo archivo.
-- Probado en PostgreSQL 16 (la imagen de desarrollo es postgres:17).
--
-- CÓMO EJECUTARLO (con el contenedor "finanzas-postgres" corriendo):
--   docker cp finanzas-schema.sql finanzas-postgres:/tmp/finanzas-schema.sql
--   docker exec finanzas-postgres psql -U finanzas -d finanzas -v ON_ERROR_STOP=1 -f /tmp/finanzas-schema.sql
-- O abre este archivo en DBeaver / pgAdmin conectado a la base "finanzas" y ejecútalo como script.
--
-- Es todo-o-nada: corre dentro de una transacción. Si algo falla, no queda nada a medias.
-- Para repetirlo desde cero, ejecuta antes finanzas-reset.sql (borra todos los datos).
-- =====================================================================
BEGIN;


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
    target_amount        numeric(14,2) CHECK (target_amount > 0),   -- sin monto, se calcula como la suma de los rubros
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

COMMIT;
