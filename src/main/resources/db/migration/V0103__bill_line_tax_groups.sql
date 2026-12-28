ALTER TABLE bill_lines
    ADD COLUMN tax_group_id uuid REFERENCES tax_groups(id) ON DELETE RESTRICT,
    ADD COLUMN tax_amount numeric(18,4),
    ADD COLUMN purchase_order_line_id uuid REFERENCES purchase_order_lines(id) ON DELETE RESTRICT;

CREATE INDEX bill_lines_tax_group_idx ON bill_lines(tax_group_id) WHERE tax_group_id IS NOT NULL;
CREATE INDEX bill_lines_po_line_idx ON bill_lines(purchase_order_line_id) WHERE purchase_order_line_id IS NOT NULL;
