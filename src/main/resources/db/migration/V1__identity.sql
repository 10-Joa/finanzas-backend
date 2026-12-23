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
