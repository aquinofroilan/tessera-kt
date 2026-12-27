ALTER TABLE bills
    ADD COLUMN supplier_invoice_number varchar(255);

CREATE UNIQUE INDEX bills_unique_supplier_invoice_number
    ON bills (organization_id, vendor_id, lower(supplier_invoice_number))
    WHERE supplier_invoice_number IS NOT NULL;
