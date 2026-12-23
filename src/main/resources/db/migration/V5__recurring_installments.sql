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
