INSERT INTO accounts (
    id,
    code,
    name,
    type,
    organization_id,
    is_active,
    is_system_account
)
SELECT
    gen_random_uuid(),
    starter.code,
    starter.name,
    starter.type,
    organizations.uuid,
    true,
    true
FROM organizations
CROSS JOIN (
    VALUES
        ('1010', 'Cash on Hand / Cash in Bank', 'ASSET'),
        ('1100', 'Accounts Receivable', 'ASSET'),
        ('1200', 'Inventory Asset', 'ASSET'),
        ('1400', 'Input VAT / Tax Receivable', 'ASSET'),
        ('2000', 'Accounts Payable', 'LIABILITY'),
        ('2100', 'Output VAT / Tax Payable', 'LIABILITY'),
        ('2150', 'Inventory Received Not Invoiced (GR/IR)', 'LIABILITY'),
        ('2160', 'Purchase Order Encumbrances', 'LIABILITY'),
        ('3000', 'Owner''s Equity / Share Capital', 'EQUITY'),
        ('3100', 'Retained Earnings', 'EQUITY'),
        ('4000', 'Sales Revenue', 'REVENUE'),
        ('5000', 'Cost of Goods Sold (COGS)', 'EXPENSE'),
        ('5100', 'Purchase Price Variance', 'EXPENSE'),
        ('6000', 'General & Operating Expenses', 'EXPENSE'),
        ('6100', 'Equipment & Maintenance Expense', 'EXPENSE')
) AS starter(code, name, type)
ON CONFLICT (organization_id, code) DO NOTHING;

ALTER TABLE products
    ADD COLUMN default_purchase_account_id uuid REFERENCES accounts(id) ON DELETE RESTRICT;

CREATE INDEX products_default_purchase_account_idx
    ON products(default_purchase_account_id);
