ALTER TABLE vendors
    ADD COLUMN status text NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN currency_code char(3) REFERENCES currencies(code) ON DELETE RESTRICT,
    ADD COLUMN tax_id varchar(64),
    ADD COLUMN billing_street varchar(255),
    ADD COLUMN billing_city varchar(128),
    ADD COLUMN billing_country varchar(128),
    ADD COLUMN billing_postal_code varchar(32),
    ADD COLUMN payment_method varchar(32),
    ADD COLUMN bank_name varchar(128),
    ADD COLUMN bank_account_name varchar(255),
    ADD COLUMN bank_account_number varchar(64),
    ADD COLUMN bank_iban varchar(34),
    ADD COLUMN bank_swift_bic varchar(11);

UPDATE vendors
SET status = CASE WHEN is_active THEN 'ACTIVE' ELSE 'INACTIVE' END;

ALTER TABLE vendors
    ADD CONSTRAINT vendors_status_chk
        CHECK (status IN ('ACTIVE', 'INACTIVE', 'BLOCKED')),
    ADD CONSTRAINT vendors_payment_method_chk
        CHECK (payment_method IS NULL OR payment_method IN ('BANK_TRANSFER', 'CHECK', 'CARD')),
    DROP COLUMN is_active;
