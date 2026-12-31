-- =====================================================================
-- Actualiza a mano una base que está en la V21: la deja en la V22. No hace falta si arrancas el backend.
-- Lo escribe db/generar.py a partir de la migración: no lo edites a mano.
-- =====================================================================
BEGIN;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '22') THEN
        RAISE EXCEPTION 'La V22 ya está aplicada en esta base';
    ELSIF NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '21') THEN
        RAISE EXCEPTION 'Antes de la V22 falta aplicar la V21';
    END IF;
END $$;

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
