# LabSlot Faculty Demo Setup Guide

Repeatable PowerShell scripts for resetting the local `labslot` PostgreSQL database, letting Flyway recreate the schema, and seeding dedicated Student, Faculty, Admin, and Resource data for live faculty demonstrations and Playwright E2E runs.

## Prerequisites

- **Docker Desktop** running with local `labslot-postgres` (`postgres:17`) and `labslot-rabbitmq` (`rabbitmq:4-management`) containers started:
  ```powershell
  docker compose up -d
  ```
- **Root `.env`** configured (copied from `.env.example` with `DB_PASSWORD`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD`, and `JWT_SECRET`).
- **Java 21** and Maven wrapper (`backend\mvnw.cmd`) for the Spring Boot backend.
- **Node.js / npm** and Playwright Chromium installed in `frontend\` for the React UI and E2E tests.

## 1. Set `LABSLOT_DEMO_PASSWORD`

All three demo accounts use the password stored in `LABSLOT_DEMO_PASSWORD` (minimum 8 characters, maximum 72 UTF-8 bytes). If you also run Playwright tests against these accounts, set `PW_E2E_PASSWORD` to the same value (or use `LabSlotE2E!2026`, which is Playwright's default fallback).

```powershell
$env:LABSLOT_DEMO_PASSWORD = "LabSlotE2E!2026"
$env:PW_E2E_PASSWORD = $env:LABSLOT_DEMO_PASSWORD
```

## 2. Reset and Seed the Database (One-Command Setup)

> **Important:** Because Flyway runs at Spring Boot startup, if the backend was already running before the database reset, restart the backend when prompted so Flyway applies `V1`–`V5` to the fresh `public` schema.

From the repository root:

```powershell
.\scripts\demo\setup-demo.ps1
```

You will be prompted to type **`RESET-LABSLOT-DEMO`** before the `public` schema in `labslot` (`labslot-postgres`) is dropped and recreated. Docker containers and volumes (`postgres_data`, `rabbitmq_data`) are preserved.

To run the reset or seed scripts individually:

```powershell
# Reset only (prompts for RESET-LABSLOT-DEMO)
.\scripts\demo\reset-demo-db.ps1

# Seed only (idempotent; detects existing accounts/resources)
.\scripts\demo\seed-demo-data.ps1
```

## 3. Demo Accounts & Seeded Resources

| Email | Display Name | Role |
|---|---|---|
| `pw.student@labslot.local` | `PW Student` | `STUDENT` |
| `pw.faculty@labslot.local` | `PW Faculty` | `FACULTY` |
| `pw.admin@labslot.local` | `PW Admin` | `ADMIN` |

Seeded `ACTIVE` resources:
- `Computer Science Lab` (`LAB`)
- `Projector - Seminar Hall` (`PROJECTOR`)
- `Laptop Inventory` (`LAPTOP`)
- `Media Camera` (`CAMERA`)
- `PW E2E Optics Lab` (`LAB`)

## 4. Start Backend and Frontend

In separate PowerShell terminals from the repository root:

```powershell
# Terminal 1 — Spring Boot Backend (port 8080, UTC timezone)
Set-Location backend
.\mvnw.cmd spring-boot:run
```

```powershell
# Terminal 2 — React + Vite Frontend (port 5173)
Set-Location frontend
npm run dev
```

## 5. Run Visible Playwright Tests

From `frontend\`:

```powershell
# Happy-path full-stack browser E2E suite (headed with 500ms slow motion)
$env:PW_SLOW_MO = "500"
npx playwright test e2e/labslot-e2e.spec.js --headed
```

```powershell
# Concurrency & Idempotency E2E suite (headed with 500ms slow motion)
$env:PW_SLOW_MO = "500"
npx playwright test e2e/labslot-concurrency-idempotency.spec.js --headed
```

## 6. Inspect Resulting Database Records

```powershell
docker exec labslot-postgres psql -U labslot_user -d labslot -c "SELECT id, name, email, role, enabled FROM users ORDER BY id;"
docker exec labslot-postgres psql -U labslot_user -d labslot -c "SELECT id, name, category, status FROM resources ORDER BY id;"
docker exec labslot-postgres psql -U labslot_user -d labslot -c "SELECT id, user_id, resource_id, status, start_time, end_time FROM bookings ORDER BY id;"
```

## 7. Clean Up After a Demonstration

To return the local database to a clean pre-demo state after the session:

```powershell
.\scripts\demo\setup-demo.ps1
```

Or to only reset the database without re-seeding:

```powershell
.\scripts\demo\reset-demo-db.ps1
```
