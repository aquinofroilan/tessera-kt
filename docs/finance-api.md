# Finance API

## Conventions

- Base URL: `/api/v1`
- All routes documented here require `Authorization: Bearer <accessToken>`.
- Requests with bodies use `Content-Type: application/json`.
- UUIDs are serialized as strings. Dates use `YYYY-MM-DD`.
- Finance routes are scoped to the caller's active organization.

## Accounts payable

### Supplier invoice numbers

`supplierInvoiceNumber` identifies the supplier's invoice. The bill's
`referenceNumber` can hold the PO reference, and each payment can have its own
`referenceNumber` for the bank or check reference.

The API trims the invoice number and preserves its case. A non-null value must
contain 1 to 255 characters. The number must be unique within an organization
and supplier, ignoring case. Void bills still reserve their invoice number.
Duplicates return `409 Conflict`. Existing bills may have a `null` invoice
number.

### `POST /finance/ap/bills`

Creates a draft bill. Requires `ap:create`. The optional
`supplierInvoiceNumber` defaults to `null`. For bills created from a purchase
order, see [Generate a bill from a purchase order](procurement-api.md#generate-a-bill-from-a-purchase-order).

#### Request

```json
{
  "vendorId": "e9c85d98-1d3f-4dc2-a303-d63940e61d19",
  "date": "2026-12-27",
  "dueDate": "2027-01-26",
  "supplierInvoiceNumber": "INV-2026-0042",
  "currencyCode": "USD",
  "lines": [
    {
      "accountId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
      "amount": 320
    }
  ]
}
```

#### `201 Created` response

Returns the bill, including its `id`, `billNumber`, `status`, and
`supplierInvoiceNumber`.

### `GET /finance/ap/bills` and `GET /finance/ap/bills/{id}`

List and detail responses include `supplierInvoiceNumber`. Both routes require
`ap:read`.

### `PUT /finance/ap/bills/{id}/supplier-invoice-number`

Sets or clears the number on a draft bill. Requires `ap:create`.

#### Request

```json
{
  "supplierInvoiceNumber": "INV-2026-0042"
}
```

| Field | Type | Required | Constraints |
|---|---|---:|---|
| `supplierInvoiceNumber` | string or null | Yes | Send `null` to clear the value. Use 1 to 255 characters for a number. |

#### `200 OK` response

Returns the updated bill. An attempt to change a bill that has left draft
returns `400 Bad Request`. If the bill ID is unavailable in the active
organization, the route returns `404 Not Found`.
