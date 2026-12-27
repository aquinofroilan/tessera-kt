# Supplier invoice numbers on vendor bills

Pass the optional `supplierInvoiceNumber` field when creating a bill with
`POST /api/v1/finance/ap/bills` or generating one with
`POST /api/v1/procurement/purchase-orders/{id}/generate-bill`.
Bill list and detail responses return this field. Bills created before this
change return `null`.

To set or correct the number on a draft, send
`PUT /api/v1/finance/ap/bills/{id}/supplier-invoice-number` with
`ap:create` permission. For example:

```json
{"supplierInvoiceNumber":"INV-2026-0042"}
```

Send an explicit `null` to clear it. The field is required in this request.
The response is the updated bill. Edits apply only to draft bills in the current
organization.

The number is trimmed and preserves the supplied case. A non-null number must
contain 1 to 255 characters. A number can only be used once per organization and
supplier, regardless of case or bill status, including void bills. A duplicate
returns HTTP 409. The PO reference and payment reference remain separate fields.
