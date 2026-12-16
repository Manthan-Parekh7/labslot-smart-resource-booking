# LabSlot — Smart Laboratory & Resource Reservation System

A full-stack university laboratory and equipment reservation platform built as a **Java 21 / Spring Boot 4.2.0 modular monolith** with **PostgreSQL 17**, **Flyway**, **Stateless JWT Security**, and a **React 19 + Vite 6 + Tailwind CSS v4** frontend.

LabSlot enforces **database-backed concurrency control** (pessimistic row locking + PostgreSQL GiST exclusion constraints) and **idempotent booking creation** (`Idempotency-Key` + SHA-256 request fingerprinting + stored JSONB responses) so simultaneous reservation attempts and network retries never create double bookings.

---

## Table of Contents

- [Project Overview & Problem Statement](#project-overview--problem-statement)
- [Key Features by Role](#key-features-by-role)
- [Technology Stack](#technology-stack)
- [Architecture Overview](#architecture-overview)
- [Booking Lifecycle & Business Rules](#booking-lifecycle--business-rules)
- [Concurrency Control Implementation](#concurrency-control-implementation)
- [Idempotency Implementation](#idempotency-implementation)
- [Database Schema & Flyway Migrations](#database-schema--flyway-migrations)
- [Project Directory Structure](#project-directory-structure)
- [Prerequisites](#prerequisites)
- [Environment Setup](#environment-setup)
- [Running Locally](#running-locally)
- [Faculty Demo Database Reset & Seeding](#faculty-demo-database-reset--seeding)
- [Testing](#testing)
- [API Endpoint Overview](#api-endpoint-overview)
- [Security Considerations](#security-considerations)
- [UI Screenshots](#ui-screenshots)
- [Known Limitations & Future Enhancements](#known-limitations--future-enhancements)

---

## Project Overview & Problem Statement

University laboratories, seminar projectors, loaner laptops, and media equipment are shared across students and faculty. Naive reservation systems that rely solely on pre-insert availability checks suffer from **race conditions** (two users booking the same resource for overlapping times) and **duplicate submissions** (users retrying timed-out requests).

LabSlot solves this by combining:
1. **Strict transactional concurrency control** in PostgreSQL so overlapping `CONFIRMED` bookings are impossible even under concurrent load.
2. **User-scoped idempotent booking APIs** so safe client retries replay the original response while mismatched payloads on a reused key are rejected with `HTTP 409 Conflict`.
3. **Role-based access control (RBAC)** separating `STUDENT`, `FACULTY`, and `ADMIN` capabilities across both backend endpoints and the React UI.

---

## Key Features by Role

### Student (`STUDENT`)
- Self-register via public registration (`POST /api/v1/auth/register`, always assigned `STUDENT`) and sign in with JWT authentication.
- Browse `ACTIVE` university resources with search, category filtering, and server-side pagination.
- Check real-time availability for any `[startTime, endTime)` UTC interval.
- Create confirmed reservations with automatic idempotency-key protection and retry safety.
- View personal booking history (`My Bookings`), inspect booking details, and cancel eligible upcoming bookings before `startTime`.

### Faculty (`FACULTY`)
- Includes all reservation, availability-checking, and cancellation capabilities for `ACTIVE` resources.
- Dedicated faculty dashboard and role-aware navigation.
- Note: Faculty accounts are promoted from registered accounts by an administrator (or via the local demo seed script); public registration cannot assign `FACULTY` or `ADMIN`.

### Administrator (`ADMIN`)
- Platform overview dashboard displaying total resource and booking counts.
- Full resource lifecycle management: create resources, edit metadata, and transition statuses (`ACTIVE`, `MAINTENANCE`, `INACTIVE`).
- Platform-wide read-only booking audit across all users (`All Bookings`).
- User management: paginated user listing, user detail inspection, role updates (`STUDENT`, `FACULTY`, `ADMIN`), and account enable/disable controls with self-modification and last-admin safeguards.

---

## Technology Stack

| Layer | Technology | Version / Details |
|---|---|---|
| **Language** | Java | `21` |
| **Backend Framework** | Spring Boot | `4.2.0` (`spring-boot-starter-parent`) |
| **Build Tool** | Maven | Maven Wrapper (`./mvnw` / `mvnw.cmd`) |
| **Persistence** | Spring Data JPA, Hibernate | `ddl-auto: validate`, UTC JDBC timezone |
| **Database & Migrations** | PostgreSQL, Flyway | PostgreSQL `17`, Flyway (`V1`–`V5`), `btree_gist` |
| **Security** | Spring Security, OAuth2 Resource Server | Stateless HS256 JWT (Nimbus), BCrypt |
| **Messaging (Provisioned)** | RabbitMQ | `4-management` (provisioned in Docker + starter dependency; not yet wired into application workflows) |
| **Frontend** | React, Vite, Tailwind CSS | React `19.1.0`, Vite `6.3.5`, Tailwind CSS `4.1.8`, JavaScript/JSX |
| **HTTP & Routing** | Axios, React Router, Lucide React | `axios ^1.9.0`, `react-router-dom ^7.6.1`, `lucide-react ^0.511.0` |
| **Testing** | JUnit 5, Mockito, Playwright | Maven Surefire (`-Duser.timezone=UTC`), `@playwright/test ^1.66.0` |
| **Local Infrastructure** | Docker Compose | `labslot-postgres`, `labslot-rabbitmq` |

---

## Architecture Overview

LabSlot is structured as a **package-by-feature modular monolith** under `com.labslot.backend` (`auth`, `user`, `resource`, `booking`, `config`, `common`) communicating with a React SPA.

```mermaid
flowchart LR
    User["Student / Faculty / Admin Browser"] --> ReactApp["React 19 + Vite SPA\n(localhost:5173)"]
    ReactApp -->|"HTTPS/HTTP REST + Bearer JWT\n+ Idempotency-Key"| Security["Spring Security Filter Chain\n(Stateless HS256 JWT + RBAC)"]

    subgraph Backend["Spring Boot 4.2.0 Modular Monolith (localhost:8080)"]
        Security --> AuthMod["auth module\n(/api/v1/auth/**)"]
        Security --> ResourceMod["resource module\n(/api/v1/resources/**)"]
        Security --> BookingMod["booking module\n(/api/v1/bookings/**)"]
        Security --> UserMod["user module\n(/api/v1/users/**)"]
    end

    AuthMod --> PG[("PostgreSQL 17\nlabslot\nFlyway V1-V5 + btree_gist")]
    ResourceMod --> PG
    BookingMod --> PG
    UserMod --> PG

    RMQ["RabbitMQ 4\n(Provisioned in Docker Compose;\nnot yet used by app workflows)"]
    Backend -. "Future async workflows" .-> RMQ
```

---

## Booking Lifecycle & Business Rules

LabSlot uses **automatic booking confirmation** for `ACTIVE` resources:

- **Booking Statuses:** `CONFIRMED`, `CANCELLED`
- **Resource Categories:** `LAB`, `PROJECTOR`, `LAPTOP`, `CAMERA`, `OTHER`
- **Resource Statuses:** `ACTIVE`, `MAINTENANCE`, `INACTIVE`
- **Interval Semantics:** Half-open UTC intervals `[startTime, endTime)` where `startTime < endTime`. Adjacent bookings (e.g., `09:00–10:00` and `10:00–11:00`) do **not** overlap.
- **Availability Rules:** A resource is available only when it exists, its status is `ACTIVE`, and no `CONFIRMED` booking overlaps `[startTime, endTime)`.
- **Cancellation Rules:** Only the booking owner or an `ADMIN` may cancel a `CONFIRMED` booking, and only while `currentTime < startTime` (evaluated using an injected UTC `Clock`). Cancelling sets `status = CANCELLED` and `cancelledAt`, immediately releasing the slot.

---

## Concurrency Control Implementation

Booking creation in [BookingService.java](./backend/src/main/java/com/labslot/backend/booking/BookingService.java) enforces three complementary layers of protection inside a single `@Transactional` database transaction:

1. **Pessimistic Resource Locking:** Acquires a `LockModeType.PESSIMISTIC_WRITE` (`SELECT ... FOR UPDATE`) lock on the target `resources` row via `ResourceRepository.findByIdForUpdate(resourceId)`, serializing concurrent booking attempts for the same resource until transaction commit or rollback.
2. **Overlap Detection Query:** Checks `BookingRepository.existsOverlappingConfirmedBooking` for any `CONFIRMED` booking satisfying `existing.startTime < requestedEndTime AND existing.endTime > requestedStartTime`.
3. **PostgreSQL Exclusion Constraint (`no_overlapping_bookings`):** Defined in [V2__create_bookings.sql](./backend/src/main/resources/db/migration/V2__create_bookings.sql) using `btree_gist` (`EXCLUDE USING gist (resource_id WITH =, tstzrange(start_time, end_time, '[)') WITH &&) WHERE (status = 'CONFIRMED')`) as the authoritative database-level guarantee.

```mermaid
sequenceDiagram
    autonumber
    participant Client
    participant Filter as Spring Security (JWT)
    participant Idem as IdempotentBookingService
    participant BookingSvc as BookingService
    participant DB as PostgreSQL 17

    Client->>Filter: POST /api/v1/bookings (Bearer JWT, Idempotency-Key)
    Filter->>Idem: Authenticated userId + request
    Note over Idem,DB: Single @Transactional boundary
    Idem->>Idem: Compute SHA-256 fingerprint (BookingRequestFingerprint)
    Idem->>DB: INSERT INTO idempotency_records ... ON CONFLICT DO NOTHING
    alt Key newly claimed (claimed == 1)
        Idem->>BookingSvc: createBooking(userId, resourceId, startTime, endTime)
        BookingSvc->>DB: SELECT * FROM resources WHERE id = ? FOR UPDATE
        BookingSvc->>BookingSvc: Verify resource.status == ACTIVE
        BookingSvc->>DB: Check overlapping CONFIRMED bookings
        alt Overlap found
            BookingSvc-->>Client: 409 Conflict (BookingConflictException, tx rolled back)
        else Slot available
            BookingSvc->>DB: INSERT INTO bookings (status = CONFIRMED)
            Idem->>DB: Store response_status (201) + response_body (JSONB)
            Idem-->>Client: 201 Created + booking JSON
        end
    else Key already exists (claimed == 0)
        Idem->>DB: Load existing idempotency_records row
        alt Request hash differs
            Idem-->>Client: 409 Conflict (IdempotencyKeyMismatchException)
        else Request hash matches
            Idem-->>Client: Replay stored response_status + response_body
        end
    end
```

---

## Idempotency Implementation

Handled by [IdempotentBookingService.java](./backend/src/main/java/com/labslot/backend/booking/IdempotentBookingService.java) and [BookingRequestFingerprint.java](./backend/src/main/java/com/labslot/backend/booking/BookingRequestFingerprint.java):

- **`Idempotency-Key` Header:** Required on `POST /api/v1/bookings` (non-blank, max 100 characters) and scoped per authenticated user via `UNIQUE (user_id, idempotency_key)`.
- **Deterministic SHA-256 Fingerprinting:** Hashes the versioned canonical string:
  `booking:v1|resourceId=<id>|startTime=<utc-iso8601>|endTime=<utc-iso8601>`
- **Atomic Key Claiming:** Uses PostgreSQL `INSERT ... ON CONFLICT DO NOTHING` in `IdempotencyRecordRepository.claimKey(...)` so concurrent duplicate requests with the same key serialize safely without race conditions.
- **Replay vs. Mismatch:**
  - Same user + same key + matching fingerprint → replays the persisted `response_status` and `JSONB` `response_body`.
  - Same user + same key + different fingerprint → throws `IdempotencyKeyMismatchException` (`HTTP 409 Conflict`).

---

## Database Schema & Flyway Migrations

All schema changes are managed in [backend/src/main/resources/db/migration](./backend/src/main/resources/db/migration) with `spring.jpa.hibernate.ddl-auto: validate` and `TIMESTAMPTZ` UTC columns:

| Migration | Summary |
|---|---|
| [V1__create_users_and_resources.sql](./backend/src/main/resources/db/migration/V1__create_users_and_resources.sql) | Creates `users` (with `chk_users_role` and `ux_users_email_lower` unique expression index) and `resources` (with category/status `CHECK` constraints and indexes). |
| [V2__create_bookings.sql](./backend/src/main/resources/db/migration/V2__create_bookings.sql) | Enables `btree_gist` extension, creates `bookings` table (`CONFIRMED`, `CANCELLED`, `start_time < end_time`), and adds `no_overlapping_bookings` GiST exclusion constraint. |
| [V3__create_idempotency_records.sql](./backend/src/main/resources/db/migration/V3__create_idempotency_records.sql) | Creates `idempotency_records` with `JSONB` `response_body`, `UNIQUE (user_id, idempotency_key)`, and `chk_idempotency_response_pair`. |
| [V4__add_booking_approval_workflow.sql](./backend/src/main/resources/db/migration/V4__add_booking_approval_workflow.sql) | Historical migration adding admin-approval columns/constraints. |
| [V5__revert_booking_approval_workflow.sql](./backend/src/main/resources/db/migration/V5__revert_booking_approval_workflow.sql) | Forward cleanup migration restoring automatic booking confirmation (`CONFIRMED`, `CANCELLED`) after precondition checks. |

---

## Project Directory Structure

```text
labslot-smart-resource-booking/
├── AGENTS.md                          # Engineering & architecture guidelines
├── docker-compose.yml                 # PostgreSQL 17 & RabbitMQ 4 services
├── .env.example                       # Environment variable template
├── backend/
│   ├── pom.xml                        # Spring Boot 4.2.0, Java 21, Surefire UTC config
│   ├── mvnw / mvnw.cmd                # Maven Wrapper
│   └── src/
│       ├── main/java/com/labslot/backend/
│       │   ├── auth/                  # Registration, login, JWT issuance & subject resolver
│       │   ├── booking/               # Concurrency-safe booking & idempotency orchestration
│       │   ├── common/                # GlobalExceptionHandler & ApiErrorResponse
│       │   ├── config/                # SecurityConfig (JWT, CORS), TimeConfig (UTC Clock)
│       │   ├── resource/              # Resource catalog, availability & admin CRUD
│       │   └── user/                  # User entity, repository & admin user management
│       ├── main/resources/
│       │   ├── application.yml        # Datasource, JPA validate, Flyway, JWT config
│       │   └── db/migration/          # Flyway SQL migrations (V1-V5)
│       └── test/                      # Unit & integration tests
├── frontend/
│   ├── package.json                   # React 19, Vite 6, Tailwind v4, Playwright
│   ├── playwright.config.js           # E2E config (workers: 1, PW_SLOW_MO support)
│   ├── e2e/
│   │   ├── labslot-e2e.spec.js        # Full-stack happy-path & RBAC browser tests
│   │   └── labslot-concurrency-idempotency.spec.js # Concurrency & idempotency browser tests
│   └── src/
│       ├── components/                # Layout (AppShell) and shared UI primitives
│       ├── context/                   # AuthContext (sessionStorage JWT state)
│       ├── features/                  # auth, bookings, dashboard, resources, users
│       ├── lib/                       # Axios apiClient & JWT helpers
│       └── routes/                    # ProtectedRoute & PublicOnlyRoute
└── scripts/
    └── demo/
        ├── README.md                  # Faculty demo runbook
        ├── reset-demo-db.ps1          # Guarded schema reset for labslot-postgres
        ├── seed-demo-data.ps1         # Demo user & resource seeding script
        └── setup-demo.ps1             # One-command demo orchestrator
```

---

## Prerequisites

- **Java 21** (JDK 21)
- **Node.js & npm** (for the React frontend and Playwright)
- **Docker Desktop** (for PostgreSQL 17 and RabbitMQ 4)
- **PowerShell** (Windows PowerShell 5.1+ if using `scripts/demo/*.ps1`)

---

## Environment Setup

Copy [`.env.example`](./.env.example) to `.env` in the repository root and set local values (never commit `.env`):

```powershell
Copy-Item .env.example .env
```

| Variable | Description | Example / Default |
|---|---|---|
| `DB_PASSWORD` | PostgreSQL password for `labslot_user` | Local secret |
| `RABBITMQ_USER` | RabbitMQ username | `labslot` |
| `RABBITMQ_PASSWORD` | RabbitMQ password | Local secret |
| `JWT_SECRET` | HS256 signing secret (at least 32 bytes) | Local secret (`>= 32` bytes) |
| `JWT_ISSUER` | Expected JWT `iss` claim | `labslot` |
| `JWT_EXPIRATION` | Token lifetime (ISO-8601 duration) | `PT15M` |

---

## Running Locally

### 1. Start Docker Infrastructure

```powershell
docker compose up -d
```

This starts `labslot-postgres` (`localhost:5432`, database `labslot`) and `labslot-rabbitmq` (`localhost:5672`, management UI `localhost:15672`).

### 2. Start the Spring Boot Backend

```powershell
Set-Location backend
.\mvnw.cmd spring-boot:run
```

> **Note on JVM Timezone:** Ensure the backend JVM runs in UTC (e.g., `-Duser.timezone=UTC` if running from an IDE run configuration) so PostgreSQL accepts the session timezone consistently. Maven Surefire already configures `-Duser.timezone=UTC` in [pom.xml](./backend/pom.xml#L124-L129).

On startup, Flyway applies `V1`–`V5` automatically and Hibernate validates the schema (`ddl-auto: validate`). The API listens on `http://localhost:8080`.

### 3. Start the React Frontend

```powershell
Set-Location frontend
npm install
npm run dev
```

The Vite dev server runs on `http://localhost:5173`.

---

## Faculty Demo Database Reset & Seeding

> **WARNING (Destructive Operation):** [reset-demo-db.ps1](./scripts/demo/reset-demo-db.ps1) and [setup-demo.ps1](./scripts/demo/setup-demo.ps1) execute `DROP SCHEMA public CASCADE; CREATE SCHEMA public;` on the local `labslot` database inside `labslot-postgres`, permanently clearing all `users`, `resources`, `bookings`, `idempotency_records`, and `flyway_schema_history` rows. Docker volumes and migration files are preserved, and the script requires typing `RESET-LABSLOT-DEMO` to proceed.

1. Set the demo password environment variable:
   ```powershell
   $env:LABSLOT_DEMO_PASSWORD = "LabSlotE2E!2026"
   $env:PW_E2E_PASSWORD = $env:LABSLOT_DEMO_PASSWORD
   ```
2. Run the one-command orchestrator from the repository root (restart the Spring Boot backend when prompted if it was already running before the reset so Flyway reapplies `V1`–`V5`):
   ```powershell
   .\scripts\demo\setup-demo.ps1
   ```

See [scripts/demo/README.md](./scripts/demo/README.md) for standalone reset/seed commands, database inspection queries, and post-demo cleanup.

### Demo Accounts & Seeded Resources

| Email | Display Name | Role |
|---|---|---|
| `pw.student@labslot.local` | `PW Student` | `STUDENT` |
| `pw.faculty@labslot.local` | `PW Faculty` | `FACULTY` |
| `pw.admin@labslot.local` | `PW Admin` | `ADMIN` |

Seeded `ACTIVE` resources: `Computer Science Lab` (`LAB`), `Projector - Seminar Hall` (`PROJECTOR`), `Laptop Inventory` (`LAPTOP`), `Media Camera` (`CAMERA`), and `PW E2E Optics Lab` (`LAB`).

---

## Testing

### Backend Maven Tests (Unit + Integration)

```powershell
Set-Location backend
.\mvnw.cmd clean test
```

### Frontend Lint & Production Build

```powershell
Set-Location frontend
npm run lint
npm run build
```

### Playwright Browser E2E Tests

Ensure Docker (`labslot-postgres`), the backend (`http://localhost:8080`), the frontend (`http://localhost:5173`), and the seeded demo accounts are running:

```powershell
Set-Location frontend

# Run all Playwright E2E suites (headless)
npm run test:e2e

# Run happy-path E2E suite in visible Chromium with 500ms slow motion
$env:PW_SLOW_MO = "500"; npx playwright test e2e/labslot-e2e.spec.js --headed

# Run concurrency & idempotency E2E suite in visible Chromium with 500ms slow motion
$env:PW_SLOW_MO = "500"; npx playwright test e2e/labslot-concurrency-idempotency.spec.js --headed

# Launch Playwright interactive UI Mode
npm run test:e2e:ui
```

---

## API Endpoint Overview

All endpoints are served under `/api/v1` and require a valid `Authorization: Bearer <token>` header unless marked **Public**. Collection endpoints support `page` (default `0`), `size` (default `20`, max `100`), and allow-listed `sort` parameters.

| Area | Method & Path | Access | Notes |
|---|---|---|---|
| **Auth** | `POST /api/v1/auth/register` | Public | Registers a new `STUDENT` account |
| **Auth** | `POST /api/v1/auth/login` | Public | Authenticates and returns JWT `accessToken` |
| **Resources** | `GET /api/v1/resources` | Authenticated | `ACTIVE` only for Student/Faculty; all statuses for Admin |
| **Resources** | `GET /api/v1/resources/{id}` | Authenticated | `ACTIVE` only for Student/Faculty; all statuses for Admin |
| **Resources** | `GET /api/v1/resources/{id}/availability` | Authenticated | Query params: `startTime`, `endTime` (ISO-8601 `Instant`) |
| **Resources** | `POST /api/v1/resources` | `ADMIN` | Creates a new `ACTIVE` resource |
| **Resources** | `PUT /api/v1/resources/{id}` | `ADMIN` | Updates resource name, category, and description |
| **Resources** | `PATCH /api/v1/resources/{id}/status` | `ADMIN` | Updates status (`ACTIVE`, `MAINTENANCE`, `INACTIVE`) |
| **Bookings** | `POST /api/v1/bookings` | Authenticated | Requires `Idempotency-Key` header; creates `CONFIRMED` booking |
| **Bookings** | `GET /api/v1/bookings/me` | Authenticated | Paginated bookings for authenticated JWT subject |
| **Bookings** | `GET /api/v1/bookings` | `ADMIN` | Paginated bookings across all users |
| **Bookings** | `GET /api/v1/bookings/{id}` | Owner or `ADMIN` | Retrieves a single booking |
| **Bookings** | `PATCH /api/v1/bookings/{id}/cancel` | Owner or `ADMIN` | Cancels `CONFIRMED` booking before `startTime` |
| **Users** | `GET /api/v1/users` | `ADMIN` | Paginated user list |
| **Users** | `GET /api/v1/users/{id}` | `ADMIN` | Retrieves user details |
| **Users** | `PATCH /api/v1/users/{id}/role` | `ADMIN` | Updates another user's role |
| **Users** | `PATCH /api/v1/users/{id}/status` | `ADMIN` | Enables/disables another user's account |

---

## Security Considerations

- **Stateless HS256 JWTs:** Signed and verified using Spring Security OAuth2 Resource Server (Nimbus) with issuer, expiration, and `ActiveUserJwtValidator` (disabled users are rejected even if holding an unexpired token).
- **Server-Side Identity & Ownership:** User identity is derived exclusively from the verified JWT `sub` claim (`AuthenticatedUserIdResolver`), never from client-supplied user IDs.
- **Password Hashing:** BCrypt hashing with `@MaxUtf8Bytes(max = 72)` validation on registration and login to prevent silent truncation.
- **Least Privilege:** Public registration always creates `STUDENT` accounts; admin user-management endpoints prevent self-demotion/self-disablement and protect the final active `ADMIN` account.
- **CORS & Error Hygiene:** CORS is restricted to `http://localhost:5173` and `http://127.0.0.1:5173`; `server.error.include-stacktrace: never` and [GlobalExceptionHandler.java](./backend/src/main/java/com/labslot/backend/common/GlobalExceptionHandler.java) prevent leaking stack traces, SQL errors, passwords, or secrets.

---

## UI Screenshots

> **Note:** The images below are **placeholders**; UI screenshots have not yet been captured into `docs/screenshots/`.

- `[Placeholder: Login & Student Registration Screens]`
- `[Placeholder: Resource Discovery & Availability Checker]`
- `[Placeholder: Booking Confirmation & Idempotency Replay Flow]`
- `[Placeholder: My Bookings & Cancellation Flow]`
- `[Placeholder: Admin Dashboard, Resource Management & User Management]`

---

## Known Limitations & Future Enhancements

- **RabbitMQ & Transactional Outbox (Not Yet Implemented):** `rabbitmq:4-management` is provisioned in [docker-compose.yml](./docker-compose.yml) and `spring-boot-starter-rabbitmq` is included in [pom.xml](./backend/pom.xml), but asynchronous event publishing (transactional outbox table, publisher confirms, idempotent consumers, DLQ/DLX) and email/notification delivery are **not yet implemented**.
- **Server-Side Resource Search/Filtering:** Resource name search and category filtering are currently applied on the loaded page in the frontend rather than via backend query parameters.
- **Idempotency Record Retention:** `idempotency_records` rows are persisted indefinitely; a scheduled cleanup/TTL policy can be added in a future migration.
- **CI/CD Pipeline:** No GitHub Actions workflow is currently configured in `.github/workflows/`.
