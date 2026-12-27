# Procurement API

## Conventions

- Base URL: `/api/v1`
- All routes documented here require `Authorization: Bearer <accessToken>`.
- Requests with bodies use `Content-Type: application/json`.
- UUIDs are serialized as strings.
- Procurement routes are scoped to the caller's active organization.

## Purchase orders

### Generate a bill from a purchase order

`POST /procurement/purchase-orders/{id}/generate-bill` creates a draft bill from
received quantities that have yet to be billed. Requires `procurement:receive`.
The PO must be partially or fully received.

#### Request

```json
{
  "supplierInvoiceNumber": "INV-2026-0042",
  "lines": [
    {
      "lineId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
      "quantity": 2
    }
  ]
}
```

| Field | Type | Required | Constraints |
|---|---|---:|---|
| `supplierInvoiceNumber` | string or null | No | Follows the [Accounts Payable invoice number rules](finance-api.md#supplier-invoice-numbers). |
| `lines` | array | No | Omit or send an empty array to bill all eligible quantities. |
| `lines[].lineId` | UUID | Yes, per line | Must identify a line on the purchase order. |
| `lines[].quantity` | number | Yes, per line | Positive and no greater than the unbilled received quantity. |
| `lines[].unitCost` | number | No | Defaults to the PO unit cost. Overrides are subject to PO price tolerance. |

#### `201 Created` response

```json
{
  "billId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "billNumber": "BILL-0001",
  "supplierInvoiceNumber": "INV-2026-0042"
}
```

The bill retains its PO reference separately. To correct the supplier invoice
number while the bill is a draft, use the
[Finance API](finance-api.md#put-financeapbillsidsupplier-invoice-number).
