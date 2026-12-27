# Inventory API

This document describes the request and response contracts for the inventory
module only.

## Conventions

- Base URL: `/api/v1`
- All routes require `Authorization: Bearer <accessToken>`.
- Requests with bodies use `Content-Type: application/json`.
- UUIDs are serialized as strings.
- `BigDecimal` values are serialized as JSON numbers.
- Date-only values use `YYYY-MM-DD`.
- Date-time values use ISO-8601 date-time strings.
- Every inventory route is scoped to the caller's current organization.
- Read routes require `inventory:read`.
- Write routes require `inventory:write`.

## Product master data

### `POST /inventory/products`

Creates a product. Requires `inventory:write`.

#### Request

```json
{
  "sku": "WIDGET-001",
  "name": "Standard Widget",
  "description": "A standard widget",
  "category": "Widgets",
  "imageUrl": "https://example.com/widget.png",
  "listPrice": 25.5,
  "priceCurrency": "USD",
  "defaultPurchaseAccountId": "e9c85d98-1d3f-4dc2-a303-d63940e61d19",
  "taxGroupId": null,
  "isLotTracked": false,
  "isSerialized": false,
  "hasExpiry": false
}
```

| Field | Type | Required | Constraints |
|---|---|---:|---|
| `sku` | string | Yes | Non-blank, max 64 characters |
| `name` | string | Yes | Non-blank, max 255 characters |
| `description` | string | No | Max 2,000 characters |
| `category` | string | No | Max 128 characters |
| `imageUrl` | string | No | Max 2,048 characters |
| `listPrice` | number | Yes | Zero or greater |
| `priceCurrency` | string | No | — |
| `defaultPurchaseAccountId` | UUID | No | Organization account of type `ASSET` or `EXPENSE`; used as the PO-line account default |
| `taxGroupId` | UUID | No | — |
| `isLotTracked` | boolean | No | Defaults to `false` |
| `isSerialized` | boolean | No | Defaults to `false` |
| `hasExpiry` | boolean | No | Defaults to `false` |

#### `201 Created` response

```json
{
  "id": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "sku": "WIDGET-001",
  "name": "Standard Widget",
  "description": "A standard widget",
  "category": "Widgets",
  "imageUrl": "https://example.com/widget.png",
  "listPrice": 25.5,
  "priceCurrency": "USD",
  "defaultPurchaseAccountId": "e9c85d98-1d3f-4dc2-a303-d63940e61d19",
  "taxGroupId": null,
  "organizationId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "isLotTracked": false,
  "isSerialized": false,
  "hasExpiry": false,
  "isActive": true,
  "createdAt": "2026-10-30T10:00:00",
  "updatedAt": "2026-10-30T10:00:00"
}
```

### `GET /inventory/products`

Lists products. Requires `inventory:read`.

#### Query parameters

| Parameter | Type | Required | Default |
|---|---|---:|---|
| `category` | string | No | — |
| `isActive` | boolean | No | `true` |
| `search` | string | No | — |

#### `200 OK` response

Returns an array of `ProductResponse` objects using the shape shown above.

### `GET /inventory/products/{id}`

Returns one product. Requires `inventory:read`.

#### `200 OK` response

Returns a `ProductResponse`.

### `PATCH /inventory/products/{id}`

Updates product fields. Requires `inventory:write`. All fields are optional.

```json
{
  "name": "Updated Widget",
  "description": "Updated description",
  "category": "Featured Widgets",
  "imageUrl": null,
  "listPrice": 27.5,
  "priceCurrency": "USD",
  "defaultPurchaseAccountId": null,
  "taxGroupId": null,
  "isLotTracked": true,
  "isSerialized": false,
  "hasExpiry": true
}
```

Returns the updated `ProductResponse` with `200 OK`.

### `DELETE /inventory/products/{id}`

Deactivates a product. Requires `inventory:write`.

Returns the resulting `ProductResponse` with `200 OK`; this is not a raw
`204 No Content` deletion.

## Product variants

### `POST /inventory/products/{productId}/variants`

Creates a product variant. Requires `inventory:write`.

```json
{
  "code": "BLUE-L",
  "name": "Blue, Large",
  "skuSuffix": "-BL-L",
  "attributes": {
    "color": "blue",
    "size": "L"
  }
}
```

`code` and `name` are required. `attributes` defaults to an empty object.

#### `201 Created` response

```json
{
  "id": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "productId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "code": "BLUE-L",
  "name": "Blue, Large",
  "skuSuffix": "-BL-L",
  "attributes": {
    "color": "blue",
    "size": "L"
  },
  "isActive": true
}
```

### `GET /inventory/products/{productId}/variants`

Lists variants for a product. Requires `inventory:read`.

Returns an array of `ProductVariantResponse` objects.

### `GET /inventory/products/{productId}/variants/{id}`

Returns one variant. Requires `inventory:read`.

### `PUT /inventory/products/{productId}/variants/{id}`

Replaces the editable variant fields. Requires `inventory:write`.

```json
{
  "name": "Blue, Large Updated",
  "skuSuffix": "-BLUE-L",
  "attributes": {
    "color": "blue",
    "size": "large"
  },
  "isActive": true
}
```

Returns the updated `ProductVariantResponse`.

### `DELETE /inventory/products/{productId}/variants/{id}`

Deactivates a variant. Requires `inventory:write`. Returns the resulting
`ProductVariantResponse`.

## Units of measure

### `POST /inventory/uoms`

Creates a unit of measure. Requires `inventory:write`.

```json
{
  "code": "BOX",
  "name": "Box",
  "description": "Box of units",
  "baseUomId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "conversionFactor": 10
}
```

`code` and `name` are required. `conversionFactor`, when supplied, must be
positive.

#### `201 Created` response

```json
{
  "id": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "code": "BOX",
  "name": "Box",
  "description": "Box of units",
  "baseUomId": null,
  "conversionFactor": 1,
  "isActive": true
}
```

### `GET /inventory/uoms`

Lists units of measure. Requires `inventory:read`.

| Query parameter | Type | Required | Default |
|---|---|---:|---|
| `activeOnly` | boolean | No | `true` |

Returns an array of `UomResponse` objects.

### `GET /inventory/uoms/{id}`

Returns one unit of measure. Requires `inventory:read`.

### `PUT /inventory/uoms/{id}`

Updates a unit of measure. Requires `inventory:write`.

```json
{
  "name": "Box",
  "description": "Box containing ten units",
  "baseUomId": null,
  "conversionFactor": 10,
  "isActive": true
}
```

Returns the updated `UomResponse`.

### `DELETE /inventory/uoms/{id}`

Deactivates a unit of measure. Requires `inventory:write`. Returns the
resulting `UomResponse`.

### `GET /inventory/uoms/convert`

Converts a quantity between units. Requires `inventory:read`.

#### Query parameters

| Parameter | Type | Required |
|---|---|---:|
| `quantity` | number | Yes |
| `fromUomId` | UUID | Yes |
| `toUomId` | UUID | Yes |

#### `200 OK` response

```json
{
  "converted": 2.5,
  "fromUomId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "toUomId": "8e7c1c02-7789-4c8f-a12a-7ac0a2dd8f91"
}
```

## Warehouses and locations

### `POST /inventory/warehouses`

Creates a warehouse. Requires `inventory:write`.

```json
{
  "code": "MAIN",
  "name": "Main Warehouse",
  "description": "Primary storage facility",
  "addressLine": "100 Example Street",
  "city": "Manila",
  "country": "PH",
  "allowNegativeStock": false
}
```

`code` and `name` are required. `allowNegativeStock` is optional.

#### `201 Created` response

```json
{
  "id": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "code": "MAIN",
  "name": "Main Warehouse",
  "description": "Primary storage facility",
  "addressLine": "100 Example Street",
  "city": "Manila",
  "country": "PH",
  "allowNegativeStock": false,
  "organizationId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "isActive": true,
  "createdAt": "2026-10-30T10:00:00",
  "updatedAt": "2026-10-30T10:00:00"
}
```

### `GET /inventory/warehouses`

Lists warehouses. Requires `inventory:read`.

| Query parameter | Type | Required | Default |
|---|---|---:|---|
| `isActive` | boolean | No | `true` |
| `search` | string | No | — |

Returns an array of `WarehouseResponse` objects.

### `GET /inventory/warehouses/{id}`

Returns one warehouse. Requires `inventory:read`.

### `PATCH /inventory/warehouses/{id}`

Updates warehouse fields. Requires `inventory:write`.

```json
{
  "name": "Main Warehouse Updated",
  "description": "Updated description",
  "addressLine": "100 Example Street",
  "city": "Manila",
  "country": "PH",
  "allowNegativeStock": true
}
```

Returns the updated `WarehouseResponse`.

### `DELETE /inventory/warehouses/{id}`

Deactivates a warehouse. Requires `inventory:write`. Returns the resulting
`WarehouseResponse`.

### `POST /inventory/locations`

Creates a warehouse location. Requires `inventory:write`.

```json
{
  "warehouseId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "parentLocationId": null,
  "code": "A-01-01",
  "type": "BIN",
  "barcode": "WH-A-01-01"
}
```

`type` must be one of `ZONE`, `AISLE`, `RACK`, `SHELF`, or `BIN`.

#### `201 Created` response

```json
{
  "id": "8e7c1c02-7789-4c8f-a12a-7ac0a2dd8f91",
  "warehouseId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "parentLocationId": null,
  "code": "A-01-01",
  "type": "BIN",
  "barcode": "WH-A-01-01"
}
```

### `GET /inventory/locations`

Lists locations for a warehouse. Requires `inventory:read`.

| Query parameter | Type | Required |
|---|---|---:|
| `warehouseId` | UUID | Yes |

Returns an array of `WarehouseLocationResponse` objects.

## Stock movements and availability

### `POST /inventory/movements`

Posts a stock movement. Requires `inventory:write`.

```json
{
  "type": "RECEIPT",
  "productId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "warehouseId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "transferToWarehouseId": null,
  "sourceLocationId": null,
  "destinationLocationId": "8e7c1c02-7789-4c8f-a12a-7ac0a2dd8f91",
  "lotNumber": "LOT-2026-001",
  "serialNumbers": ["SN-001", "SN-002"],
  "quantity": 2,
  "unitCost": 10.5,
  "reference": "PO-10001",
  "notes": "Initial receipt",
  "occurredAt": "2026-10-30T10:00:00",
  "expiryDate": "2027-10-30"
}
```

`type` must be one of `RECEIPT`, `ISSUE`, `TRANSFER`, `ADJUSTMENT`,
`OPENING_BALANCE`, `WIP_ISSUE`, or `WIP_RECEIPT`. `productId`, `warehouseId`,
and `quantity` are required.

#### `201 Created` response

```json
{
  "id": "9f1d1c8b-3f3e-4c8f-a12a-7ac0a2dd8f91",
  "type": "RECEIPT",
  "productId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "warehouseId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "transferToWarehouseId": null,
  "sourceLocationId": null,
  "destinationLocationId": "8e7c1c02-7789-4c8f-a12a-7ac0a2dd8f91",
  "lotNumber": "LOT-2026-001",
  "serialNumbers": ["SN-001", "SN-002"],
  "quantity": 2,
  "unitCost": 10.5,
  "reference": "PO-10001",
  "notes": "Initial receipt",
  "occurredAt": "2026-10-30T10:00:00",
  "organizationId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "createdBy": "7a2c3d4e-5f60-4a7b-8c9d-0e1f2a3b4c5d",
  "createdAt": "2026-10-30T10:00:01"
}
```

### `POST /inventory/movements/{id}/reverse`

Creates a reversal movement for an existing movement. Requires
`inventory:write`.

Returns the reversal as a `StockMovementResponse` with `201 Created`.

### `GET /inventory/movements`

Lists stock movements. Requires `inventory:read`.

| Query parameter | Type | Required |
|---|---|---:|
| `productId` | UUID | No |
| `warehouseId` | UUID | No |
| `type` | enum | No |
| `from` | ISO date-time | No |
| `to` | ISO date-time | No |
| `lotNumber` | string | No |

Returns an array of `StockMovementResponse` objects.

### `GET /inventory/stock-on-hand`

Returns quantity for one product and warehouse. Requires `inventory:read`.

| Query parameter | Type | Required |
|---|---|---:|
| `productId` | UUID | Yes |
| `warehouseId` | UUID | Yes |
| `lotNumber` | string | No |

```json
{
  "productId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "warehouseId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "quantity": 125
}
```

### `GET /inventory/stock-on-hand/lots`

Returns the lot breakdown for one product and warehouse. Requires
`inventory:read`.

| Query parameter | Type | Required |
|---|---|---:|
| `productId` | UUID | Yes |
| `warehouseId` | UUID | Yes |

```json
[
  {
    "productId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
    "warehouseId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
    "lotNumber": "LOT-2026-001",
    "quantity": 50
  }
]
```

### `GET /inventory/lots/{lotNumber}/genealogy`

Returns all movements associated with a lot. Requires `inventory:read`.

Returns an array of `StockMovementResponse` objects.

### `GET /inventory/picking-suggestions`

Returns lot-level suggestions for fulfilling a requested quantity. Requires
`inventory:read`.

| Query parameter | Type | Required |
|---|---|---:|
| `productId` | UUID | Yes |
| `warehouseId` | UUID | Yes |
| `quantity` | number | Yes |

Returns an array of `LotOnHandResponse` objects, ordered by the server's
picking policy.

## Serial numbers

### `GET /inventory/serials`

Lists in-stock serial numbers for a product and warehouse. Requires
`inventory:read`.

| Query parameter | Type | Required |
|---|---|---:|
| `productId` | UUID | Yes |
| `warehouseId` | UUID | Yes |

```json
[
  {
    "id": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
    "productId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
    "serialNumber": "SN-001",
    "status": "IN_STOCK",
    "currentWarehouseId": "8e7c1c02-7789-4c8f-a12a-7ac0a2dd8f91",
    "lotNumber": "LOT-2026-001",
    "createdAt": "2026-10-30T10:00:00",
    "updatedAt": "2026-10-30T10:00:00"
  }
]
```

### `GET /inventory/serials/{serialNumber}`

Returns one serial number. `productId` remains a required query parameter.

Returns the serial response above with `200 OK`, or `404 Not Found` when it
does not exist in the organization.

## Inventory holds

### `POST /inventory/holds`

Places inventory on hold. The controller returns the persisted hold entity.

```json
{
  "productId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "warehouseId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "lotNumber": "LOT-2026-001",
  "serialNumbers": ["SN-001"],
  "quantity": 1,
  "reference": "SO-10001",
  "notes": "Reserved for customer order"
}
```

#### Response shape

```json
{
  "id": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "organizationId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "productId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "warehouseId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "lotNumber": "LOT-2026-001",
  "serialNumbers": ["SN-001"],
  "quantity": 1,
  "reference": "SO-10001",
  "notes": "Reserved for customer order",
  "status": "ACTIVE",
  "createdAt": "2026-10-30T10:00:00",
  "createdBy": "7a2c3d4e-5f60-4a7b-8c9d-0e1f2a3b4c5d",
  "releasedAt": null,
  "releasedBy": null
}
```

`status` is `ACTIVE` or `RELEASED`. These routes currently do not declare a
specific `@PreAuthorize` annotation, but still require an authenticated
organization context.

### `POST /inventory/holds/{id}/release`

Releases a hold and returns the updated hold entity.

### `GET /inventory/holds`

Lists holds using Spring Data pagination.

| Query parameter | Type | Required |
|---|---|---:|
| `productId` | UUID | No |
| `page` | integer | No |
| `size` | integer | No |
| `sort` | string | No |

#### `200 OK` response

```json
{
  "content": [],
  "pageable": {},
  "totalElements": 0,
  "totalPages": 0,
  "last": true,
  "size": 20,
  "number": 0,
  "sort": {},
  "numberOfElements": 0,
  "first": true,
  "empty": true
}
```

The exact pagination metadata follows the application's Spring Data Jackson
configuration.

## Reorder rules

### `POST /inventory/reorder-rules`

Creates a reorder rule. Requires `inventory:write`.

```json
{
  "productId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "warehouseId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "reorderPoint": 25,
  "safetyStock": 10
}
```

`productId`, `warehouseId`, and `reorderPoint` are required. Numeric thresholds
must be zero or greater.

#### `201 Created` response

```json
{
  "id": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "productId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "warehouseId": "8e7c1c02-7789-4c8f-a12a-7ac0a2dd8f91",
  "reorderPoint": 25,
  "safetyStock": 10,
  "organizationId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "createdAt": "2026-10-30T10:00:00",
  "updatedAt": "2026-10-30T10:00:00"
}
```

### `GET /inventory/reorder-rules`

Lists reorder rules. Requires `inventory:read`.

Returns an array of `ReorderRuleResponse` objects.

### `GET /inventory/reorder-rules/{id}`

Returns one reorder rule. Requires `inventory:read`.

### `PATCH /inventory/reorder-rules/{id}`

Updates `reorderPoint` and/or `safetyStock`. Requires `inventory:write`.

```json
{
  "reorderPoint": 30,
  "safetyStock": 12
}
```

Returns the updated `ReorderRuleResponse`.

### `DELETE /inventory/reorder-rules/{id}`

Deletes a reorder rule. Requires `inventory:write`. Returns `204 No Content`.

## Inventory counts

### `POST /inventory/counts`

Creates a physical inventory count session. Requires `inventory:write`.

```json
{
  "code": "COUNT-2026-001",
  "warehouseId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "scheduledFor": "2026-11-01",
  "notes": "Monthly count"
}
```

`code` and `warehouseId` are required.

#### `201 Created` response

Returns a `CountSessionResponse`:

```json
{
  "id": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "code": "COUNT-2026-001",
  "warehouseId": "8e7c1c02-7789-4c8f-a12a-7ac0a2dd8f91",
  "status": "DRAFT",
  "scheduledFor": "2026-11-01",
  "startedAt": null,
  "postedAt": null,
  "notes": "Monthly count",
  "lines": [
    {
      "id": "9f1d1c8b-3f3e-4c8f-a12a-7ac0a2dd8f91",
      "lineNumber": 1,
      "productId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
      "productSku": "WIDGET-001",
      "productName": "Standard Widget",
      "expectedQuantity": 100,
      "countedQuantity": null,
      "varianceQuantity": null,
      "adjustmentMovementId": null,
      "notes": null
    }
  ]
}
```

Count statuses are `DRAFT`, `COUNTING`, `POSTED`, and `CANCELLED`.

### `GET /inventory/counts`

Lists count sessions. Requires `inventory:read`.

| Query parameter | Type | Required |
|---|---|---:|
| `status` | enum | No |

`status` is case-insensitive. An invalid status returns `400`:

```json
{
  "error": "Invalid status 'unknown'"
}
```

### `GET /inventory/counts/{id}`

Returns one count session and its lines. Requires `inventory:read`.

### `POST /inventory/counts/{id}/lines/{lineId}/record-count`

Records a physical count. Requires `inventory:write`.

```json
{
  "countedQuantity": 98,
  "notes": "Two units damaged"
}
```

`countedQuantity` is required and cannot be negative. Returns the updated
`CountSessionResponse`.

### `POST /inventory/counts/{id}/post`

Posts a count session and creates any required adjustment movements. Requires
`inventory:write`.

Returns the updated `CountSessionResponse`.

### `POST /inventory/counts/{id}/cancel`

Cancels a count session. Requires `inventory:write`.

Returns the updated `CountSessionResponse`.

## Inventory reports

All report routes require `inventory:read`.

### `GET /inventory/reports/valuation`

Returns the organization inventory valuation.

```json
{
  "costingMethod": "FIFO",
  "lines": [
    {
      "productId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
      "warehouseId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
      "quantity": 100,
      "totalValue": 1050
    }
  ],
  "totalValue": 1050
}
```

### `GET /inventory/reports/stock-on-hand`

Returns stock totals, optionally as of a historical date.

| Query parameter | Type | Required |
|---|---|---:|
| `productId` | UUID | No |
| `warehouseId` | UUID | No |
| `asOfDate` | ISO date-time | No |

```json
{
  "asOfDate": "2026-10-30T10:00:00",
  "lines": [
    {
      "productId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
      "warehouseId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
      "quantity": 100
    }
  ]
}
```

### `GET /inventory/reports/movements`

Returns movement history with a running balance.

| Query parameter | Type | Required |
|---|---|---:|
| `productId` | UUID | No |
| `warehouseId` | UUID | No |
| `from` | ISO date-time | No |
| `to` | ISO date-time | No |

```json
{
  "productId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "warehouseId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "from": "2026-10-01T00:00:00",
  "to": "2026-10-30T23:59:59",
  "lines": [
    {
      "id": "9f1d1c8b-3f3e-4c8f-a12a-7ac0a2dd8f91",
      "type": "RECEIPT",
      "productId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
      "warehouseId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
      "transferToWarehouseId": null,
      "quantity": 100,
      "unitCost": 10.5,
      "occurredAt": "2026-10-30T10:00:00",
      "runningBalance": 100
    }
  ]
}
```

### `GET /inventory/reports/low-stock`

Returns products at or below their reorder point.

```json
{
  "lines": [
    {
      "productId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
      "warehouseId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
      "onHand": 5,
      "reorderPoint": 25,
      "safetyStock": 10,
      "shortfall": 20
    }
  ]
}
```

### `GET /inventory/reports/expiry`

Returns lots expiring within a number of days.

| Query parameter | Type | Required | Default |
|---|---|---:|---:|
| `daysUntilExpiry` | integer | No | `30` |

```json
{
  "lines": [
    {
      "productId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
      "warehouseId": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
      "lotNumber": "LOT-2026-001",
      "quantity": 10,
      "expiryDate": "2026-11-15"
    }
  ]
}
```

## Common errors

Validation errors are returned when request fields violate their constraints.
Authorization failures generally use the application's standard error shape:

```json
{
  "error": "Authentication required"
}
```

Common statuses are `400` for invalid input or business rules, `401` for
missing/invalid authentication, `403` for missing inventory permissions, `404`
for missing resources, and `409` for conflicts.
