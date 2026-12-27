-- Marcar una cuota como pagada sin un pago propio (ADR 0039). Solo amplía: no cambia ningún dato.
-- El interés que el banco cargó a la tarjeta con esa cuota: si la cuota vuelve a pendiente, se borra.
ALTER TABLE installments ADD COLUMN interest_transaction_id uuid;
ALTER TABLE installments ADD CONSTRAINT fk_inst_interest FOREIGN KEY (interest_transaction_id, workspace_id)
    REFERENCES transactions (id, workspace_id);
CREATE INDEX ix_inst_interest ON installments (interest_transaction_id) WHERE interest_transaction_id IS NOT NULL;
