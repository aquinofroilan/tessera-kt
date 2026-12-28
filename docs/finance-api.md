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

### `PUT /finance/ap/bills/{id}/tax-group`

Applies the tax group to every line of a draft vendor bill. Requires `ap:create` and
`tax:read`. Use the ID of an active tax group in the current organization,
or send `{"taxGroupId": null}` to clear the group.

Returns the updated bill with tax and totals recalculated in bill currency
and base currency. Saving leaves the bill in draft. Approval posts the saved tax amount.

### `PUT /finance/ap/bills/{id}/line-tax-groups`

Updates one or more lines atomically. Requires `ap:create` and `tax:read`.
Each entry in `lines` has a `lineId` and a `taxGroupId`. Send
`taxGroupId: null` to clear tax on a line. Omitted lines keep their saved tax.
The response is the updated bill, including each line's ID, tax group,
calculated tax, and source PO line ID when available.

On creation, a line's `taxGroupId` overrides the request's default group.
Omitting both fields uses the active organization default. An explicit
`null` at either level suppresses the fallback for the affected lines.
PO-generated drafts use the product tax group or the active organization
default when the product has no group. Tax is rounded half up per line
to the bill currency's decimal places. The line taxes are summed and the
aggregate tax and total are converted and rounded to base currency.

`GET /api/v1/organization/settings` returns `defaultTaxGroupId`.
Send an active group ID in a settings `PUT` or `PATCH` to set the
default, or send `null` to clear it. Omitting the field preserves the setting.
If the configured group is later deactivated, new bills skip that fallback.

Existing bills have null line tax amounts until explicitly edited as drafts.
Their saved header totals and journal entries are preserved. The first line
tax edit recalculates legacy draft lines using the saved header group for
lines omitted from the request. On bills with line tax, the response's header
`taxGroupId` is populated when all lines share a group.

### `GET /finance/ap/bills/funding-accounts`

Lists the ledger accounts that can fund a bill payment. Requires `ap:pay`.
The list includes active asset accounts with cash codes `1000` and `1010`,
and active asset accounts linked to an active bank account in the same
organization. Use the returned ledger account ID as `fundingAccountId`.

#### `200 OK` response

```json
[
  {
    "id": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
    "code": "1000",
    "name": "Cash"
  }
]
```

### `POST /finance/ap/bills/{id}/payments`

Records a full or partial payment on an approved or partially paid bill.
Requires `ap:pay`. The journal debits Accounts Payable and credits the
funding account.

#### Request

```json
{
  "paymentDate": "2026-12-27",
  "amount": 320,
  "paymentMethod": "BANK_TRANSFER",
  "referenceNumber": "BANK-2026-0042",
  "fundingAccountId": "0d4f0a08-d851-4938-8b38-5d11e2a68811"
}
```

| Field | Type | Required | Constraints |
|---|---|---:|---|
| `paymentDate` | date | Yes | Date the payment was made. |
| `amount` | number | Yes | Positive amount in the bill currency, up to the outstanding balance. |
| `paymentMethod` | string | Yes | `CASH`, `CHECK`, `BANK_TRANSFER`, `CREDIT_CARD`, or `OTHER`. |
| `referenceNumber` | string or null | No | Bank transaction or check reference. |
| `fundingAccountId` | UUID or null | No | Must be an eligible ledger account. Omit it to use the default cash account, code `1000`. |

#### `201 Created` response

Returns the payment with the actual `fundingAccountId` and its `journalEntryId`.
An ineligible funding account returns `400 Bad Request`.

### `GET /finance/ap/bills/{id}/payments`

Returns the bill's payments. Requires `ap:read`. The `fundingAccountId` and
`journalEntryId` identify the ledger account and journal used for each payment.
Older payments may have a null funding account when it could not be identified
from their journal.
