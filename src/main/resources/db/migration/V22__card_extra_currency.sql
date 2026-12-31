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
