INSERT INTO currencies (code, name, symbol, decimal_places)
VALUES
    ('USD', 'US Dollar', '$', 2),
    ('EUR', 'Euro', '€', 2),
    ('GBP', 'Pound Sterling', '£', 2),
    ('JPY', 'Japanese Yen', '¥', 0),
    ('PHP', 'Philippine Peso', '₱', 2)
ON CONFLICT (code) DO NOTHING;

ALTER TABLE purchase_orders
    ADD COLUMN currency_code char(3);

UPDATE purchase_orders po
SET currency_code = COALESCE(
    (SELECT v.currency_code FROM vendors v WHERE v.id = po.vendor_id),
    (SELECT o.base_currency FROM organizations o WHERE o.uuid = po.organization_id),
    'USD'
);

ALTER TABLE purchase_orders
    ALTER COLUMN currency_code SET NOT NULL,
    ADD CONSTRAINT purchase_orders_currency_code_fk
        FOREIGN KEY (currency_code) REFERENCES currencies(code) ON DELETE RESTRICT;
