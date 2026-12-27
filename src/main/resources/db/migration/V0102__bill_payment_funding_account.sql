ALTER TABLE bill_payments
    ADD COLUMN funding_account_id uuid REFERENCES accounts(id) ON DELETE RESTRICT;

-- Recover the account only when the payment's own journal has one credit line.
WITH payment_credits AS (
    SELECT p.id AS payment_id,
           line.account_id,
           count(*) OVER (PARTITION BY p.id) AS credit_count
    FROM bill_payments p
    JOIN journal_entries entry ON entry.id = p.journal_entry_id
        AND entry.organization_id = p.organization_id
        AND entry.source_reference = 'BILL-PAYMENT-' || p.id::text
    JOIN journal_entry_lines line ON line.journal_entry_id = entry.id AND line.credit > 0
    JOIN accounts account ON account.id = line.account_id AND account.organization_id = p.organization_id
)
UPDATE bill_payments p
SET funding_account_id = credit.account_id
FROM payment_credits credit
WHERE p.id = credit.payment_id AND credit.credit_count = 1;
