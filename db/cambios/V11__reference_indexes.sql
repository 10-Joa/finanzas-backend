-- =====================================================================
-- Actualiza a mano una base que está en la V10: la deja en la V11. No hace falta si arrancas el backend.
-- Lo escribe db/generar.py a partir de la migración: no lo edites a mano.
-- =====================================================================
BEGIN;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '11') THEN
        RAISE EXCEPTION 'La V11 ya está aplicada en esta base';
    ELSIF NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '10') THEN
        RAISE EXCEPTION 'Antes de la V11 falta aplicar la V10';
    END IF;
END $$;

-- Columnas que se consultan al editar, borrar o restaurar un movimiento y al calcular el saldo de una cuenta de destino.
CREATE INDEX ix_tx_to_account ON transactions (workspace_id, to_account_id, date) WHERE to_account_id IS NOT NULL AND deleted_at IS NULL;
CREATE INDEX ix_inst_payment ON installments (payment_transaction_id) WHERE payment_transaction_id IS NOT NULL;
CREATE INDEX ix_plans_purchase ON installment_plans (purchase_transaction_id) WHERE purchase_transaction_id IS NOT NULL;
CREATE INDEX ix_contrib_transaction ON savings_contributions (transaction_id) WHERE transaction_id IS NOT NULL;

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '11', 'reference indexes', 'SQL', 'V11__reference_indexes.sql', -1489843365, current_user, 0, true FROM flyway_schema_history;

COMMIT;
