-- Un plan tiene de 1 a 120 cuotas (ADR 0043): el API ya lo exigía y ahora también la base, por si el dato llega por otro lado.
ALTER TABLE installment_plans ADD CONSTRAINT ck_installment_plans_count CHECK (installments_count BETWEEN 1 AND 120);

-- Cuándo se le recordó que su cuenta se va a eliminar, para no repetir el aviso.
ALTER TABLE users ADD COLUMN deletion_reminded_at timestamptz;
