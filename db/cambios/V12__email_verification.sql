-- =====================================================================
-- Actualiza a mano una base que está en la V11: la deja en la V12. No hace falta si arrancas el backend.
-- Lo escribe db/generar.py a partir de la migración: no lo edites a mano.
-- =====================================================================
BEGIN;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '12') THEN
        RAISE EXCEPTION 'La V12 ya está aplicada en esta base';
    ELSIF NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '11') THEN
        RAISE EXCEPTION 'Antes de la V12 falta aplicar la V11';
    END IF;
END $$;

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

COMMIT;
