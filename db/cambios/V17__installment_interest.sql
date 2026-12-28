-- =====================================================================
-- Actualiza a mano una base que está en la V16: la deja en la V17. No hace falta si arrancas el backend.
-- Lo escribe db/generar.py a partir de la migración: no lo edites a mano.
-- =====================================================================
BEGIN;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '17') THEN
        RAISE EXCEPTION 'La V17 ya está aplicada en esta base';
    ELSIF NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '16') THEN
        RAISE EXCEPTION 'Antes de la V17 falta aplicar la V16';
    END IF;
END $$;

-- Marcar una cuota como pagada sin un pago propio (ADR 0039). Solo amplía: no cambia ningún dato.
-- El interés que el banco cargó a la tarjeta con esa cuota: si la cuota vuelve a pendiente, se borra.
ALTER TABLE installments ADD COLUMN interest_transaction_id uuid;
ALTER TABLE installments ADD CONSTRAINT fk_inst_interest FOREIGN KEY (interest_transaction_id, workspace_id)
    REFERENCES transactions (id, workspace_id);
CREATE INDEX ix_inst_interest ON installments (interest_transaction_id) WHERE interest_transaction_id IS NOT NULL;

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '17', 'installment interest', 'SQL', 'V17__installment_interest.sql', -255234329, current_user, 0, true FROM flyway_schema_history;

COMMIT;
