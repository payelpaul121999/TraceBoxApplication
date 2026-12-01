# TraceBox – QR Code Based Inventory Management (Backend)

TraceBox is a secure REST backend for tracking stock with QR codes. Admins register items and print QR labels;
users scan a label with the Android app, see the item and its current stock, and submit **stock-in / stock-out
requests**. Nothing changes in inventory until an **admin approves** the request. Every decision is recorded.

## Contents
1. [Technology stack](#1-technology-stack)
2. [Architecture](#2-architecture)
3. [Database & ER diagram](#3-database--er-diagram)
4. [Configuration](#4-configuration)
5. [Running the application](#5-running-the-application)
6. [Authentication](#6-authentication)
7. [API reference](#7-api-reference)
8. [QR code workflow](#8-qr-code-workflow)
9. [Stock approval workflow](#9-stock-approval-workflow)
10. [Sample requests and responses](#10-sample-requests-and-responses)
11. [Errors and status codes](#11-errors-and-status-codes)
12. [Testing](#12-testing)
13. [Security notes](#13-security-notes)
14. [Android integration notes](#14-android-integration-notes)
15. [Known limitations](#15-known-limitations)

---

## 1. Technology stack

| Concern | Choice |
|---|---|
| Language / runtime | Java 21 |
| Framework | Spring Boot 3.5.x (Web, Validation, Actuator) |
| Persistence | Spring Data JPA / Hibernate, PostgreSQL 16 |
| Migrations | Flyway (`src/main/resources/db/migration`) |
| Security | Spring Security, stateless JWT (JJWT 0.12), BCrypt |
| QR codes | ZXing 3.5 (PNG) |
| API docs | springdoc-openapi (Swagger UI) |
| Tests | JUnit 5, Mockito, AssertJ, Spring Boot Test, Testcontainers |
| Build / ship | Maven, multi-stage Dockerfile, docker-compose |

## 2. Architecture

Layered: `controller → service → repository → database`. Controllers never expose JPA entities; they use
DTOs (Java records) converted by small mapper classes. All services use constructor injection.

```
com.tracebox.inventory
├── config        typed properties (JWT, QR, admin bootstrap, login protection), OpenAPI, clock, scheduling
├── security      JwtService, JwtAuthenticationFilter, SecurityConfig, 401/403 JSON handlers, UserPrincipal
├── auth          login / register / logout / change-password, admin bootstrap, login lockout, revoked tokens
├── user          User entity, profile service + controller
├── role          Role entity
├── item          items CRUD, search/filter specifications
├── qrcode        QR generation (ZXing), admin management, user-side validation
├── inventory     inventory rows (locking queries), admin + user views
├── stock         stock update requests (user side)
├── approval      approve / reject, approval history
├── transaction   immutable stock ledger
└── common        exceptions + GlobalExceptionHandler, ApiResponse / PageResponse, enums, utilities
```

Key design decisions

* **Inventory is only ever changed by an approved request**, inside one transaction (see section 9).
* **Opaque QR tokens**: a QR image contains only a random token such as `QR-8F7A92BC1D3E5A07`; database ids
  are never encoded. Each item has at most one ACTIVE QR code (enforced by a partial unique index).
* **Soft delete**: `DELETE /admin/items/{id}` deactivates the item so history stays intact.
* **Authorities come from the database on every request**, so deactivating an account or changing a password
  takes effect immediately instead of when the token expires.
* **Standard envelope** for every response: `success`, `message`, `data`, `timestamp`.

## 3. Database & ER diagram

Schema is created by Flyway: `V1` tables, `V2` seeds roles `ADMIN`/`USER`, `V3` revoked tokens (logout),
`V4` `users.password_changed_at`. Hibernate runs with `ddl-auto: validate`, so a mapping that does not match
the schema stops the application at startup.

```mermaid
erDiagram
    roles ||--o{ users : "has"
    users ||--o{ items : "created_by"
    items ||--o{ item_qr_codes : "has"
    items ||--|| inventory : "stock"
    items ||--o{ stock_update_requests : "for"
    item_qr_codes ||--o{ stock_update_requests : "scanned via"
    users ||--o{ stock_update_requests : "submits (user_id)"
    users ||--o{ stock_update_requests : "reviews (reviewed_by)"
    stock_update_requests ||--o| approval_history : "decided by"
    stock_update_requests ||--o| stock_transactions : "applied as"
    users ||--o{ approval_history : "admin_id"
    items ||--o{ stock_transactions : "ledger"

    roles { bigint id PK  varchar role_name UK  varchar description }
    users { bigint id PK  bigint role_id FK  varchar name  varchar email UK  varchar password  varchar phone  varchar profile_image  boolean is_active  timestamptz password_changed_at  timestamptz created_at  timestamptz updated_at }
    items { bigint id PK  varchar item_name  varchar sku UK  varchar description  varchar category  varchar unit  int min_stock_level  boolean is_active  bigint created_by FK  timestamptz created_at  timestamptz updated_at }
    item_qr_codes { bigint id PK  bigint item_id FK  varchar qr_token UK  varchar qr_image_url  varchar status  timestamptz created_at }
    inventory { bigint id PK  bigint item_id FK_UK  int available_quantity  timestamptz updated_at }
    stock_update_requests { bigint id PK  bigint item_id FK  bigint qr_code_id FK  bigint user_id FK  varchar operation  int quantity  varchar remarks  varchar status  bigint reviewed_by FK  timestamptz reviewed_at  varchar rejection_reason  timestamptz created_at }
    approval_history { bigint id PK  bigint request_id FK_UK  bigint admin_id FK  varchar action  varchar comments  timestamptz created_at }
    stock_transactions { bigint id PK  bigint item_id FK  bigint request_id FK_UK  varchar transaction_type  int quantity  int previous_quantity  int new_quantity  bigint approved_by FK  timestamptz created_at }
    revoked_tokens { varchar jti PK  timestamptz expires_at  timestamptz revoked_at }
```

Database-level safety nets: `CHECK (available_quantity >= 0)`, `CHECK (quantity > 0)`, status/operation checks,
`UNIQUE(request_id)` on both `approval_history` and `stock_transactions`, a CHECK tying `status` to
`reviewed_by/reviewed_at`, and `UNIQUE(item_id) WHERE status='ACTIVE'` on QR codes.

## 4. Configuration

All secrets come from environment variables (copy `.env.example` to `.env`, never commit it).

| Variable | Required | Purpose |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | yes (defaults in `dev` profile) | PostgreSQL connection |
| `JWT_SECRET` | **yes, no default** | Base64, at least 32 bytes. Generate: `openssl rand -base64 48` |
| `JWT_EXPIRATION_MS` | no (3600000) | Access-token lifetime |
| `ADMIN_BOOTSTRAP_ENABLED`, `ADMIN_NAME`, `ADMIN_EMAIL`, `ADMIN_PASSWORD` | first start | Creates the first admin if none exists |
| `LOGIN_MAX_ATTEMPTS`, `LOGIN_LOCK_MINUTES` | no (5 / 15) | Brute-force protection on `/auth/login` |
| `FORWARD_HEADERS_STRATEGY` | no (`none`) | Set `native` behind a reverse proxy so client IPs are correct |
| `QR_IMAGE_SIZE` | no (300) | PNG size in pixels (100–1000) |
| `SPRING_PROFILES_ACTIVE` | no (`dev`) | `dev` (SQL logging, Swagger on) or `prod` (quiet, Swagger off unless `SWAGGER_ENABLED=true`) |
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | docker-compose | Database container |

**Admin bootstrap**: on startup, only if no ADMIN exists, one is created from `ADMIN_EMAIL`/`ADMIN_PASSWORD`
(password policy enforced; startup fails on a weak password). It never changes or promotes an existing account
and never logs the password. Set `ADMIN_BOOTSTRAP_ENABLED=false` after the first run. Public registration
can only ever create `USER` accounts.

## 5. Running the application

### Locally
```bash
cp .env.example .env                       # edit: passwords, JWT_SECRET, ADMIN_EMAIL/PASSWORD
docker compose up -d postgres              # or use any PostgreSQL 14+
set -a; source .env; set +a                # export the variables into your shell
mvn spring-boot:run
```
Flyway creates the schema and seeds the roles automatically.

### With Docker (app + database)
```bash
cp .env.example .env                       # edit values
docker compose up --build
```
The app listens on `http://localhost:8080`; health check: `GET /actuator/health`.

### Swagger UI
`http://localhost:8080/swagger-ui.html` (OpenAPI JSON at `/v3/api-docs`). Log in via `/api/v1/auth/login`,
press **Authorize** and paste the access token. Disabled in the `prod` profile unless `SWAGGER_ENABLED=true`.

## 6. Authentication

1. `POST /api/v1/auth/login` with email and password returns an `accessToken`.
2. Send it on every request: `Authorization: Bearer <accessToken>`.
3. `POST /api/v1/auth/logout` revokes the token immediately (stored by its `jti` until it would have expired).
4. Changing the password invalidates **all** earlier tokens and returns a fresh one (section 14).
5. After 5 failed logins for the same email + IP the API answers `429` with a `Retry-After` header.

Roles: `ADMIN` → `/api/v1/admin/**`, `USER` → `/api/v1/user/**`, any signed-in account → `/api/v1/profile/**`
and the auth endpoints. Missing/invalid token → `401`; wrong role → `403`.

## 7. API reference

All paths are prefixed with `/api/v1`. Listing endpoints take `page` (0-based), `size` (max 100), `sortBy`,
`direction` (`asc`/`desc`). Only whitelisted sort fields are accepted (otherwise `400` lists the allowed ones).

| Method | Path | Role | Description |
|---|---|---|---|
| POST | `/auth/login` | public | Log in, returns JWT |
| POST | `/auth/register` | public | Register a USER account |
| POST | `/auth/logout` | any | Revoke the current token |
| POST | `/auth/change-password` | any | Change password, returns a new token |
| POST | `/admin/items` | ADMIN | Create item (+ inventory row, optional `initialQuantity`) |
| GET | `/admin/items` | ADMIN | List; filters `category`, `active` |
| GET | `/admin/items/search` | ADMIN | Search `q` (name or SKU), plus `category`, `active` |
| GET | `/admin/items/{id}` | ADMIN | Details incl. `availableQuantity` |
| PUT | `/admin/items/{id}` | ADMIN | Update (also `active` to reactivate); stock cannot be edited |
| DELETE | `/admin/items/{id}` | ADMIN | Deactivate (soft delete) |
| POST | `/admin/items/{itemId}/qr` | ADMIN | Generate QR; `?regenerate=true` replaces the active one |
| GET | `/admin/items/{itemId}/qr` | ADMIN | QR history of an item |
| GET | `/admin/qr/{qrId}/download` | ADMIN | PNG (active codes only) |
| PATCH | `/admin/qr/{qrId}/deactivate` | ADMIN | Deactivate a QR code |
| POST | `/user/qr/validate` | USER | Validate a scanned token, returns item + stock |
| POST | `/user/stock-requests` | USER | Submit STOCK_IN / STOCK_OUT (status PENDING) |
| GET | `/user/stock-requests` | USER | Own history; filters `status`, `from`, `to` (`yyyy-MM-dd`, UTC) |
| GET | `/user/stock-requests/{id}` | USER | Own request (someone else's → 404) |
| GET | `/user/inventory/{itemId}` | USER | Current stock of an active item |
| GET | `/admin/approvals/pending` | ADMIN | Pending queue (oldest first), optional `from`/`to` |
| GET | `/admin/approvals` | ADMIN | All requests; filters `status`, `from`, `to` |
| GET | `/admin/approvals/{requestId}` | ADMIN | Request + current stock + recorded decision |
| POST | `/admin/approvals/{requestId}/approve` | ADMIN | Approve (optional `{"comments": ""}`) |
| POST | `/admin/approvals/{requestId}/reject` | ADMIN | Reject (`reason` required) |
| GET | `/admin/approvals/history` | ADMIN | Decisions; filters `action`, `from`, `to` |
| GET | `/admin/inventory` | ADMIN | Stock of all items |
| GET | `/admin/inventory/low-stock` | ADMIN | Active items at or below `minStockLevel` |
| GET | `/admin/inventory/{itemId}/transactions` | ADMIN | Stock ledger of an item |
| GET | `/profile` | any | Profile and account details |
| PUT | `/profile` | any | Update name, phone, profile image URL |
| POST | `/profile/change-password` | any | Same as `/auth/change-password` |

## 8. QR code workflow

1. Admin creates an item, then `POST /admin/items/{id}/qr`. The backend generates a random token
   (`QR-` + 64 random bits, collision-checked) and stores it as an ACTIVE code.
2. Admin downloads the PNG (`/admin/qr/{qrId}/download`) and prints the label. The image encodes only the token.
3. The Android app scans the label and calls `POST /user/qr/validate {"qrToken": "..."}`.
4. The backend accepts the token only if it exists, is ACTIVE and belongs to an active item; otherwise `400`
   (`Invalid QR code`, `QR code has been deactivated`, ...). On success it returns the item, category, unit and stock.
5. Regenerating (`?regenerate=true`) deactivates the old code first, so only one code per item is ever usable.

## 9. Stock approval workflow

```
User scans QR ─► validate ─► POST /user/stock-requests ─► request saved as PENDING (inventory unchanged)
                                                              │
                                   Admin: approve ────────────┤──────────── Admin: reject
                                      │                                         │
        ONE transaction:                                          status=REJECTED, reason stored,
        1 lock the request row (FOR UPDATE)                       history row written,
        2 lock the inventory row (FOR UPDATE)                     inventory + ledger untouched
        3 check stock (no negative inventory)
        4 update inventory (e.g. 20 → 25)
        5 status=APPROVED, reviewer + time
        6 insert stock_transactions (previous/new qty)
        7 insert approval_history
```

* A request is decided **exactly once**: a second approve/reject gets `409` ("has already been approved/rejected").
  Approving a rejected request or rejecting an approved one is refused the same way.
* **Insufficient stock** → `409`, everything rolls back, the request stays `PENDING` (the admin can reject it).
* **Concurrency**: locks are always taken in the order request → inventory (no deadlocks). Competing approvals
  for the same item queue on the inventory row and each sees the latest committed quantity. A 5 s `lock_timeout`
  turns a stuck lock into `409 "please retry"`. The behaviour is proven by `ConcurrentApprovalIT`.
* If the item was deactivated after the request was made, approval is refused (reject it instead).

## 10. Sample requests and responses

```bash
BASE=http://localhost:8080/api/v1
```

**Login**
```bash
curl -s -X POST $BASE/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"admin@example.com","password":"ChangeMe#12345"}'
```
```json
{
  "success": true,
  "message": "Login successful",
  "data": {
    "accessToken": "eyJhbGciOiJIUzM4NCJ9...",
    "tokenType": "Bearer",
    "expiresInSeconds": 3600,
    "user": { "id": 1, "name": "System Admin", "email": "admin@example.com", "role": "ADMIN", "active": true,
              "createdAt": "2026-12-01T09:00:00Z", "updatedAt": "2026-12-01T09:00:00Z" }
  },
  "timestamp": "2026-12-01T09:05:12.481Z"
}
```

**Register a user**
```bash
curl -s -X POST $BASE/auth/register -H 'Content-Type: application/json' \
  -d '{"name":"Asha","email":"asha@example.com","password":"Passw0rd#1","phone":"+919876543210"}'
```

**Create an item with an opening stock of 20** (admin)
```bash
curl -s -X POST $BASE/admin/items -H "Authorization: Bearer $ADMIN" -H 'Content-Type: application/json' \
  -d '{"itemName":"Laptop","sku":"LAP-001","category":"Electronics","unit":"pcs","minStockLevel":5,"initialQuantity":20}'
```
```json
{ "success": true, "message": "Item created",
  "data": { "id": 1, "itemName": "Laptop", "sku": "LAP-001", "category": "Electronics", "unit": "pcs",
            "minStockLevel": 5, "active": true, "availableQuantity": 20, "createdById": 1,
            "createdAt": "2026-12-01T09:10:00Z", "updatedAt": "2026-12-01T09:10:00Z" },
  "timestamp": "2026-12-01T09:10:00.120Z" }
```

**Generate a QR code, then download it**
```bash
curl -s -X POST $BASE/admin/items/1/qr -H "Authorization: Bearer $ADMIN"
curl -s -o laptop-qr.png $BASE/admin/qr/1/download -H "Authorization: Bearer $ADMIN"
```
```json
{ "success": true, "message": "QR code generated",
  "data": { "id": 1, "itemId": 1, "qrToken": "QR-8F7A92BC1D3E5A07",
            "qrImageUrl": "/api/v1/admin/qr/1/download", "status": "ACTIVE", "createdAt": "2026-12-01T09:11:00Z" },
  "timestamp": "2026-12-01T09:11:00.050Z" }
```

**Validate a scanned QR** (user)
```bash
curl -s -X POST $BASE/user/qr/validate -H "Authorization: Bearer $USER" -H 'Content-Type: application/json' \
  -d '{"qrToken":"QR-8F7A92BC1D3E5A07"}'
```
```json
{ "success": true, "message": "QR code is valid",
  "data": { "qrToken": "QR-8F7A92BC1D3E5A07", "qrStatus": "ACTIVE", "itemId": 1, "itemName": "Laptop",
            "sku": "LAP-001", "description": null, "category": "Electronics", "unit": "pcs", "availableQuantity": 20 },
  "timestamp": "2026-12-01T09:12:00.300Z" }
```

**Submit a stock-in request** (user) – stock stays 20
```bash
curl -s -X POST $BASE/user/stock-requests -H "Authorization: Bearer $USER" -H 'Content-Type: application/json' \
  -d '{"qrToken":"QR-8F7A92BC1D3E5A07","operation":"STOCK_IN","quantity":5,"remarks":"New shipment"}'
```
```json
{ "success": true, "message": "Stock request submitted and pending approval",
  "data": { "id": 1, "itemId": 1, "itemName": "Laptop", "sku": "LAP-001", "unit": "pcs", "qrCodeId": 1,
            "userId": 2, "userName": "Asha", "operation": "STOCK_IN", "quantity": 5, "remarks": "New shipment",
            "status": "PENDING", "createdAt": "2026-12-01T09:13:00Z" },
  "timestamp": "2026-12-01T09:13:00.210Z" }
```

**Approve** (admin) – stock becomes 25
```bash
curl -s -X POST $BASE/admin/approvals/1/approve -H "Authorization: Bearer $ADMIN" \
  -H 'Content-Type: application/json' -d '{"comments":"Shipment verified"}'
```
```json
{ "success": true, "message": "Stock request approved and inventory updated",
  "data": { "id": 1, "status": "APPROVED", "operation": "STOCK_IN", "quantity": 5, "reviewedById": 1,
            "reviewedAt": "2026-12-01T09:20:00Z", "...": "..." },
  "timestamp": "2026-12-01T09:20:00.400Z" }
```

**Ledger entry** – `GET /admin/inventory/1/transactions`
```json
{ "success": true, "message": "Success",
  "data": { "content": [ { "id": 1, "itemId": 1, "itemName": "Laptop", "requestId": 1, "transactionType": "STOCK_IN",
                           "quantity": 5, "previousQuantity": 20, "newQuantity": 25, "approvedById": 1,
                           "approvedByName": "System Admin", "createdAt": "2026-12-01T09:20:00Z" } ],
            "page": 0, "size": 20, "totalElements": 1, "totalPages": 1, "first": true, "last": true },
  "timestamp": "2026-12-01T09:21:00.100Z" }
```

**Reject** (admin)
```bash
curl -s -X POST $BASE/admin/approvals/2/reject -H "Authorization: Bearer $ADMIN" \
  -H 'Content-Type: application/json' -d '{"reason":"Wrong item scanned"}'
```

## 11. Errors and status codes

Every error uses the same envelope, e.g. a validation failure:
```json
{ "success": false, "message": "Validation failed",
  "data": { "quantity": "Quantity must be greater than zero" },
  "timestamp": "2026-12-01T09:30:00.000Z" }
```

| Status | When |
|---|---|
| 400 | Validation errors, malformed JSON, invalid/deactivated QR, invalid sort field, wrong current password |
| 401 | Missing/invalid/expired/revoked token, wrong email or password |
| 403 | Wrong role, deactivated account |
| 404 | Unknown id, or another user's request |
| 409 | Duplicate email/SKU, already-processed request, insufficient stock, lock timeout, active QR already exists |
| 429 | Too many failed logins (`Retry-After` header) |
| 500 | Unexpected error (details only in the server log) |

## 12. Testing

```bash
mvn test       # unit tests (Mockito) – no Docker needed
mvn verify     # unit tests + integration tests (*IT) – needs Docker for Testcontainers
```

| Class | Covers |
|---|---|
| `AuthServiceTest`, `LoginAttemptServiceTest`, `JwtServiceTest` | login, registration, password change, lockout, token validation |
| `ItemServiceTest` | item create/update/deactivate, duplicate SKU, opening balance |
| `QrCodeServiceTest`, `QrValidationServiceTest`, `QrImageGeneratorTest` | token format, regenerate ordering, validation rules, PNG decodes back to the token |
| `StockRequestServiceTest` | request submission rules, ownership, DTO validation |
| `ApprovalServiceTest` | approve/reject, 20→25, insufficient stock, duplicate decisions, inactive items |
| `AuthAndSecurityIT` | real login/logout, role-based authorization both ways, lockout, password-change invalidation, headers |
| `InventoryWorkflowIT` | the full laptop example end to end, rejection, QR lifecycle, item management, filters |
| `ConcurrentApprovalIT` | simultaneous approvals never double-apply or go negative (real PostgreSQL row locks) |

Integration tests start a PostgreSQL container automatically and are skipped when Docker is unavailable.

## 13. Security notes

* BCrypt password hashes; the hash is never serialised. Password policy: 8–72 chars, a letter and a digit.
* JWT: HMAC-signed, issuer checked, `jti` per token, secret only from the environment and verified at startup.
* Stateless API (no cookies), therefore CSRF protection is disabled by design.
* Brute-force protection is in-memory and per instance; use a shared store (e.g. Redis) if you run several instances.
* A token issued in the same clock second as a password change is not invalidated (JWT `iat` has 1 s resolution).
* Security headers: `X-Content-Type-Options`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`,
  HSTS over HTTPS, `Cache-Control: no-store` on authenticated responses. No CORS (the Android client does not need it).
* Run behind HTTPS (reverse proxy / load balancer); set `FORWARD_HEADERS_STRATEGY=native`.

## 14. Android integration notes

* Store the access token securely (EncryptedSharedPreferences) and add it with a Retrofit/OkHttp interceptor.
* Parse the envelope `{success, message, data, timestamp}`; on errors, `data` may hold per-field messages.
* Treat `401` as "log in again" and `429` as "wait `Retry-After` seconds".
* **Change password returns `data.accessToken`** – replace the stored token with it, because every older token
  stops working at that moment.
* Scan flow: CameraX/ML Kit reads the QR text → `POST /user/qr/validate` → show item + stock →
  `POST /user/stock-requests` → show "pending approval" and poll `GET /user/stock-requests/{id}`.
* Dates in filters are UTC calendar days (`yyyy-MM-dd`).

## 15. Known limitations

* Single stock location per item; no user-management API (activating/deactivating users is done in the database).
* No password-reset, e-mail verification or refresh-token flow; access tokens last 1 hour by default.
* Profile images are stored as URLs; file upload is not implemented.
* Item opening balance (`initialQuantity`) is not recorded in the ledger because ledger rows require a request.
