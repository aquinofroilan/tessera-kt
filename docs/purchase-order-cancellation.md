# Purchase order cancellation

`POST /api/v1/procurement/purchase-orders/{id}/cancel` requires `procurement:write` and takes no request body.

The order must belong to the current organization, have no receipt timestamp and have zero received and billed quantities on every line.

| State | Result |
| --- | --- |
| DRAFT | Cancel without posting a journal entry. |
| APPROVED | Post an equal and opposite encumbrance using the original accounts and cost centers, then cancel in the same transaction. |
| PARTIALLY_RECEIVED, RECEIVED, CLOSED, CANCELLED | Reject the request without changing the order, inventory or journals. |

Success returns the updated PO with status `CANCELLED` and a cancellation timestamp. Cancellation never reverses stock or clears receipt history.

If the approved commitment cannot be uniquely identified or released, the transaction rolls back. A concurrent receipt and cancellation serialize on the PO. Refresh the order after a rejected or uncertain request before retrying.

## Closing a purchase order

`POST /api/v1/procurement/purchase-orders/{id}/close` requires `procurement:write`. Only a `RECEIVED` order with at least one line and matching ordered, received and billed quantities on every line can close. A rejected request leaves the order available for further billing. Closure records the status and audit event without posting journals or moving stock.

PO responses include a derived `billingStatus`. It is `UNBILLED` when no quantities are billed, `FULLY_BILLED` when each line is billed for its entire ordered quantity, and `PARTIALLY_BILLED` otherwise. Generating a bill increments billed quantities. This field does not indicate approval, payment or subsequent voiding of a vendor bill.
