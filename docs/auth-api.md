# Authentication API

This document describes the request and response contracts for the authentication
module only.

## Conventions

- Base URL: `/api/v1`
- JSON requests must use `Content-Type: application/json`.
- Authenticated requests use `Authorization: Bearer <accessToken>`.
- Timestamps are serialized as ISO-8601 date-time strings.
- UUID values are serialized as strings.
- Unless noted otherwise, validation failures and application errors use the
  application's standard error response.

## Authentication and account endpoints

### `POST /auth/signup`

Creates a user and their initial organization. No authentication required.

#### Request

```json
{
  "username": "jane.doe",
  "password": "password123",
  "email": "jane@example.com",
  "firstName": "Jane",
  "lastName": "Doe",
  "orgName": "Example Inc.",
  "orgSlug": "example-inc",
  "orgDescription": "Example organization",
  "orgBaseCurrency": "USD",
  "orgFiscalYearStart": "2026-01-01T00:00:00",
  "orgTimezone": "Asia/Manila",
  "orgLegalName": "Example Incorporated",
  "orgTradeName": "Example"
}
```

| Field | Type | Required | Constraints |
|---|---|---:|---|
| `username` | string | Yes | 3–50 characters |
| `password` | string | Yes | At least 8 characters |
| `email` | string | Yes | Valid email |
| `firstName` | string | Yes | Non-blank |
| `lastName` | string | Yes | Non-blank |
| `orgName` | string | Yes | Non-blank |
| `orgSlug` | string | Yes | Non-blank |
| `orgDescription` | string | No | — |
| `orgBaseCurrency` | string | Yes | Non-blank |
| `orgFiscalYearStart` | string | Yes | ISO local date-time |
| `orgTimezone` | string | Yes | Non-blank |
| `orgLegalName` | string | Yes | Non-blank |
| `orgTradeName` | string | Yes | Non-blank |

#### `201 Created` response

```json
{
  "message": "User registered successfully",
  "userId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e"
}
```

### `POST /auth/signin`

Authenticates with username and password. No authentication required.

#### Request

```json
{
  "username": "jane.doe",
  "password": "password123"
}
```

#### `200 OK` response

```json
{
  "accessToken": "<access-token>",
  "refreshToken": "<refresh-token>",
  "username": "jane.doe",
  "roles": ["ROLE_USER"],
  "organizationId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "expiresAt": "2026-10-30T12:00:00",
  "refreshTokenExpiresAt": "2026-11-29T12:00:00"
}
```

After five failed attempts from an IP address, the endpoint returns `429` for
the block duration.

### `POST /auth/refresh`

Rotates the access and refresh tokens. No authentication required.

#### Request

```json
{
  "refreshToken": "<refresh-token>"
}
```

#### `200 OK` response

Returns the same `AuthResponse` shape as [`POST /auth/signin`](#post-authsignin).

### `POST /auth/logout`

Revokes the session represented by the bearer token. The endpoint is
idempotent and returns success even when no bearer token is supplied.

#### Request headers

```http
Authorization: Bearer <access-token>
```

#### `200 OK` response

```json
{
  "message": "Logged out successfully"
}
```

### `POST /auth/change-password`

Changes the authenticated user's password.

#### Request

```json
{
  "currentPassword": "old-password",
  "newPassword": "new-password"
}
```

Both passwords are required; `newPassword` must be at least eight characters.

#### `200 OK` response

```json
{
  "message": "Password changed successfully"
}
```

### `POST /auth/forgot-password`

Requests a password-reset email. No authentication required. The response is
deliberately identical whether or not the email belongs to an account.

#### Request

```json
{
  "email": "jane@example.com"
}
```

#### `200 OK` response

```json
{
  "message": "If an account with that email exists, a password reset link has been sent."
}
```

### `POST /auth/reset-password`

Resets a password using a reset token. No authentication required.

#### Request

```json
{
  "token": "<password-reset-token>",
  "newPassword": "new-password"
}
```

#### `200 OK` response

```json
{
  "message": "Password has been reset successfully"
}
```

### `POST /auth/login-link/request`

Requests a passwordless login link. No authentication required. The response
does not reveal whether the email exists.

#### Request

```json
{
  "email": "jane@example.com"
}
```

#### `200 OK` response

```json
{
  "message": "If an account with that email exists, a login link has been sent."
}
```

### `POST /auth/login-link/consume`

Consumes a passwordless login token and creates a session. No authentication
required.

#### Request

```json
{
  "token": "<login-link-token>"
}
```

#### `200 OK` response

Returns the same `AuthResponse` shape as [`POST /auth/signin`](#post-authsignin).

### `GET /auth/me/permissions`

Returns the authenticated caller's roles and permissions for the current
organization.

#### `200 OK` response

```json
{
  "userId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "organizationId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "roles": ["ROLE_USER"],
  "permissions": ["session:read"]
}
```

### `GET /auth/organizations`

Lists organizations available to the authenticated user.

#### `200 OK` response

```json
[
  {
    "organizationId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
    "name": "Example Inc.",
    "orgSlug": "example-inc",
    "roles": ["ROLE_USER"],
    "isCurrent": true,
    "isActive": true
  }
]
```

### `POST /auth/organizations/switch`

Creates a new session for an organization the authenticated user can access.

#### Request

```json
{
  "organizationId": "8e7c1c02-7789-4c8f-a12a-7ac0a2dd8f91"
}
```

#### `200 OK` response

Returns the `AuthResponse` shape described for [`POST /auth/signin`](#post-authsignin).

## Session management

All session-management endpoints require authentication and the corresponding
session permission, unless the caller has the `SUPER_ADMIN` role.

### `GET /auth/sessions`

#### `200 OK` response

```json
[
  {
    "id": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
    "ipAddress": "203.0.113.10",
    "userAgent": "Mozilla/5.0",
    "createdAt": "2026-10-30T10:00:00",
    "expiresAt": "2026-11-29T10:00:00",
    "current": true
  }
]
```

### `DELETE /auth/sessions/{sessionId}`

Revokes one session.

#### `200 OK` response

```json
{
  "message": "Session revoked"
}
```

### `DELETE /auth/sessions`

Revokes all sessions except the current session.

#### `200 OK` response

```json
{
  "message": "All other sessions revoked"
}
```

## Invitations

Invitation creation, listing, and revocation require the corresponding
invitation permission. Validation and acceptance are public.

### `POST /auth/invitations`

#### Request

```json
{
  "email": "new.user@example.com",
  "role": "ROLE_USER"
}
```

#### `201 Created` response

```json
{
  "message": "Invitation created",
  "token": "<invitation-token>"
}
```

### `GET /auth/invitations`

#### `200 OK` response

```json
[
  {
    "id": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
    "email": "new.user@example.com",
    "role": "ROLE_USER",
    "status": "PENDING",
    "invitedBy": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
    "expiresAt": "2026-11-06T10:00:00",
    "createdAt": "2026-10-30T10:00:00"
  }
]
```

### `GET /auth/invitations/accepted`

Returns accepted invitations for the authenticated user's active organization.
Requires `invitation:read`. Acceptance history is retained separately from the
pending invitation list.

#### `200 OK` response

```json
[
  {
    "id": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
    "email": "new.user@example.com",
    "role": "MEMBER",
    "status": "ACCEPTED",
    "invitedBy": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
    "expiresAt": "2026-11-06T10:00:00",
    "createdAt": "2026-10-30T10:00:00",
    "acceptedAt": "2026-10-30T10:15:00"
  }
]
```

### `POST /auth/invitations/validate`

#### Request

```json
{
  "token": "<invitation-token>"
}
```

#### `200 OK` response

```json
{
  "email": "new.user@example.com",
  "role": "ROLE_USER",
  "organizationId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "existingUser": false
}
```

### `POST /auth/invitations/accept`

For an existing user, only `token` is needed. A new user also supplies the
optional account fields.

#### Request

```json
{
  "token": "<invitation-token>",
  "username": "new.user",
  "password": "password123",
  "firstName": "New",
  "lastName": "User"
}
```

#### `200 OK` response

```json
{
  "message": "Invitation accepted successfully"
}
```

### `DELETE /auth/invitations/{id}`

#### `200 OK` response

```json
{
  "message": "Invitation revoked"
}
```

## API keys

API-key operations require the `apikey:manage` permission.

### `POST /auth/api-keys`

#### Request

```json
{
  "name": "Reporting integration",
  "permissions": ["report:read"],
  "expiresAt": "2027-10-30T00:00:00"
}
```

`permissions` must contain at least one non-blank permission. `expiresAt` is
optional.

#### `201 Created` response

```json
{
  "id": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
  "name": "Reporting integration",
  "rawKey": "<shown-once-api-key>",
  "keyPrefix": "tsr_",
  "permissions": ["report:read"],
  "organizationId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
  "expiresAt": "2027-10-30T00:00:00",
  "createdAt": "2026-10-30T10:00:00"
}
```

`rawKey` is returned only when the key is created.

### `GET /auth/api-keys`

#### `200 OK` response

```json
[
  {
    "id": "0d4f0a08-d851-4938-8b38-5d11e2a68811",
    "name": "Reporting integration",
    "keyPrefix": "tsr_",
    "permissions": ["report:read"],
    "organizationId": "2f6d6c6d-8db0-4b2a-91da-6f9d1c8b3f3e",
    "isActive": true,
    "lastUsedAt": null,
    "expiresAt": "2027-10-30T00:00:00",
    "createdAt": "2026-10-30T10:00:00"
  }
]
```

### `DELETE /auth/api-keys/{id}`

#### `200 OK` response

```json
{
  "message": "API key revoked"
}
```

## OAuth2

OAuth2 routes use `/api/v1/oauth2`, not `/api/v1/auth`.

### `POST /oauth2/clients`

Registers an OAuth2 client for the current organization. Requires the
`settings:write` permission.

#### Request

```json
{
  "name": "Example application",
  "redirectUris": ["https://client.example.com/oauth/callback"],
  "allowedScopes": ["openid", "profile"]
}
```

#### `200 OK` response

```json
{
  "clientId": "client_123",
  "clientSecret": "<client-secret>",
  "name": "Example application"
}
```

### `POST /oauth2/authorize`

Creates an authorization code for the authenticated user.

#### Request

```json
{
  "clientId": "client_123",
  "redirectUri": "https://client.example.com/oauth/callback",
  "scopes": ["openid", "profile"]
}
```

#### `200 OK` response

```json
{
  "code": "<authorization-code>",
  "redirectUri": "https://client.example.com/oauth/callback"
}
```

### `POST /oauth2/token`

Exchanges an authorization code for an access token. This endpoint is public;
the client credentials are supplied in the request body.

#### Request

```json
{
  "grantType": "authorization_code",
  "code": "<authorization-code>",
  "redirectUri": "https://client.example.com/oauth/callback",
  "clientId": "client_123",
  "clientSecret": "<client-secret>"
}
```

#### `200 OK` response

```json
{
  "access_token": "<access-token>",
  "token_type": "Bearer",
  "expires_in": 3600
}
```

## Common error shapes

Authentication failures generally use:

```json
{
  "error": "Authentication required"
}
```

Examples of endpoint-specific authentication errors include:

```json
{
  "error": "Invalid username or password"
}
```

```json
{
  "error": "Invalid or expired refresh token"
}
```

Status codes depend on the failure, commonly `400` for validation or business
rule failures, `401` for missing or invalid authentication, `403` for
insufficient permissions, `404` for missing resources, and `429` for login
throttling.
