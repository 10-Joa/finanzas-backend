-- Columnas que se consultan al editar, borrar o restaurar un movimiento y al calcular el saldo de una cuenta de destino.
CREATE INDEX ix_tx_to_account ON transactions (workspace_id, to_account_id, date) WHERE to_account_id IS NOT NULL AND deleted_at IS NULL;
CREATE INDEX ix_inst_payment ON installments (payment_transaction_id) WHERE payment_transaction_id IS NOT NULL;
CREATE INDEX ix_plans_purchase ON installment_plans (purchase_transaction_id) WHERE purchase_transaction_id IS NOT NULL;
CREATE INDEX ix_contrib_transaction ON savings_contributions (transaction_id) WHERE transaction_id IS NOT NULL;
