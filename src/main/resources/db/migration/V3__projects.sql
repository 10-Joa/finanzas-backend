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
