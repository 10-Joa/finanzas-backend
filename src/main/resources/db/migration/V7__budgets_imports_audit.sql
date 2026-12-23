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
