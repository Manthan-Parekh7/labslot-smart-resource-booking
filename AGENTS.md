# AGENTS.md — LabSlot Engineering Guidelines

Engineering conventions and operational rules for AI coding agents and contributors working on **LabSlot** (Smart Laboratory & Resource Reservation System).

---

## 1. Project Overview

LabSlot is a university laboratory and equipment reservation platform built as a **modular monolith**.

### Capabilities
- **Users (Students / Faculty):** Register and authenticate, browse university resources, check availability, reserve resources, cancel reservations, and view booking history.
- **Administrators:** Manage resources, manage resource availability, monitor reservations, and manage maintenance states.

### Repository Layout & Current Baseline
- `backend/` — Spring Boot Maven project (base package: `com.labslot.backend`, entry point: `LabSlotApplication`)
- `backend/src/main/resources/application.yml` — Spring Boot configuration (optionally imports root `.env`)
- `backend/src/main/resources/db/migration/` — Flyway SQL migrations (`V1__create_users_and_resources.sql`, `V2__create_bookings.sql`)
- `docker-compose.yml` — Local PostgreSQL 17 (`labslot-postgres`) and RabbitMQ 4 (`labslot-rabbitmq`)
- `.env.example` — Template for local environment variables (`DB_PASSWORD`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD`)

> Note: Check the actual codebase before assuming a module, endpoint, migration, or dependency is already implemented.

---

## 2. Technology Stack

| Layer | Technology |
| --- | --- |
| Language | Java 21 |
| Framework | Spring Boot 4.2.x (Maven wrapper `./mvnw` / `mvnw.cmd`) |
| Persistence | Spring Data JPA, Hibernate (`ddl-auto: validate`), PostgreSQL 17, Flyway |
| Security | Spring Security + JWT |
| Messaging | RabbitMQ 4 (`spring-boot-starter-rabbitmq`) |
| Frontend | React (planned; under `frontend/` when added) |
| Testing | JUnit 5, Mockito, Testcontainers (PostgreSQL & RabbitMQ) |
| Local Infra | Docker Compose |

---

## 3. Package Architecture (Modular Monolith)

Organize backend code **package-by-feature** under `com.labslot.backend`:

```text
com.labslot.backend
├── auth           # Registration, login, JWT issuance/validation
├── user           # User domain, profile, roles
├── resource       # University resources, availability, maintenance
├── booking        # Reservations, cancellations, history, overlap protection
├── idempotency    # User-scoped idempotency keys and stored responses
├── outbox         # Transactional outbox table, polling/relay, publisher confirms
├── notification   # RabbitMQ consumers and notification dispatch
├── config         # Security, Jackson, RabbitMQ, JPA, OpenAPI/Web configuration
└── common         # Shared exceptions, error response DTOs, pagination, utilities
```

Rules:
- Separate controller, service, repository, entity, DTO, and mapper/event concerns cleanly within each module.
- Keep module boundaries clear; do not introduce microservices or unnecessary layers/abstractions.

---

## 4. Core System Design Rules

### Concurrency & Booking Integrity
- Never rely solely on pre-insert availability checks.
- Execute booking creation, cancellation, and state transitions inside database transactions.
- Acquire a **pessimistic write lock** on the target resource row during booking creation.
- Preserve PostgreSQL `EXCLUDE USING gist` exclusion constraints (`no_overlapping_bookings` on `resource_id` + `tstzrange(start_time, end_time, '[)')` where `status = 'CONFIRMED'`).
- Handle cancellation and state transitions transactionally and safely.

### Idempotency
- Scope idempotency keys per user with a database unique constraint.
- Compute and validate request fingerprints; reject key reuse with a mismatched payload.
- Persist the original response status and body, and replay it on duplicate requests.
- Handle concurrent duplicate requests with the same idempotency key safely.
- Keep the idempotency record and booking mutation in the appropriate transaction boundary.

### Asynchronous Processing (RabbitMQ + Transactional Outbox)
- Persist domain state changes (e.g., booking created/cancelled) and outbox event rows in the **same database transaction**.
- Publish outbox events reliably to RabbitMQ using **publisher confirms**.
- Never assume exactly-once delivery; design all RabbitMQ consumers to be **idempotent**.
- Configure retry policies and dead-letter queues/exchanges (DLQ/DLX) for failed deliveries.

---

## 5. Coding Conventions

- Use clear, meaningful names following standard Java naming conventions.
- Prefer **constructor injection** over field injection.
- Use dedicated **DTOs** (or Java `record`s) for all API requests and responses; **never** expose JPA entities from controllers.
- Keep controllers thin (HTTP mapping, validation, principal extraction, delegation); place business logic in services and persistence in repositories.
- Use Java `enum`s for fixed domain states (e.g., user roles, resource categories/statuses, booking statuses).
- Validate request payloads with **Jakarta Bean Validation** (`@Valid`, `@NotNull`, `@NotBlank`, etc.).
- Handle errors centrally via `@RestControllerAdvice` returning consistent error payloads.
- Apply `@Transactional` at service boundaries with appropriate `readOnly` flags for queries.
- Avoid unnecessary Lombok annotations (prefer explicit constructors/code where clearer; never use `@Data` blindly on JPA entities).
- Never hardcode credentials or secrets; use environment variables / `.env` (untracked).
- Never log passwords, JWTs, secrets, or sensitive personal data.

---

## 6. Database & Migration Conventions

- **PostgreSQL is the source of truth.**
- Manage **all** schema changes through versioned Flyway migrations in `backend/src/main/resources/db/migration/` (`V{n}__{description}.sql`).
- Keep `spring.jpa.hibernate.ddl-auto: validate` — never switch to `update` or `create`.
- Use `BIGINT GENERATED BY DEFAULT AS IDENTITY` primary keys unless there is a justified alternative.
- Use `TIMESTAMPTZ` for all timestamp columns and store/handle timestamps in **UTC**.
- Define explicit foreign keys, `CHECK` constraints, unique indexes, and performance indexes with meaningful names (e.g., `fk_*`, `chk_*`, `idx_*`, `ux_*`).
- **Never modify an already-applied (or committed) Flyway migration** — create a new versioned migration instead.
- Preserve referential integrity (`ON DELETE RESTRICT` where appropriate) and never introduce destructive schema changes without explicit user approval.

---

## 7. API & Security Conventions

- Serve RESTful endpoints under `/api/v1/...`.
- Use standard HTTP methods (`GET`, `POST`, `PUT`, `PATCH`, `DELETE`) and accurate status codes (`200`, `201`, `204`, `400`, `401`, `403`, `404`, `409`, `422`, etc.).
- Validate all incoming payloads and return consistent structured error responses.
- Paginate collection endpoints where appropriate (`Pageable` / structured page responses).
- Enforce authentication and role/ownership authorization on the backend.
- **Never trust client-supplied user IDs** when ownership can be derived from the authenticated Spring Security principal.

---

## 8. Testing Conventions

- Write **unit tests** (JUnit 5 + Mockito) for domain/service business logic.
- Write **integration tests** for repositories, Flyway migrations, security, REST endpoints, and messaging.
- Use **Testcontainers** for PostgreSQL and RabbitMQ integration tests (do not rely on mocked DBs for SQL/constraint behavior).
- Explicitly test:
  - Concurrent booking attempts using independent transactions / threads.
  - Duplicate API requests with the same (and mismatched) idempotency keys.
  - RabbitMQ message redelivery, consumer idempotency, retries, and DLQ handling.
- Never weaken, skip, or delete a test just to make a build pass.
- Run relevant tests before declaring any task complete.

---

## 9. Git Conventions

Follow **Conventional Commits**:

- Allowed prefixes: `feat`, `fix`, `refactor`, `test`, `docs`, `chore`, `build`, `ci`
- Examples:
  - `feat(user): add user entity and repository`
  - `feat(resource): implement resource availability endpoints`
  - `test(booking): add concurrent booking integration tests`
  - `docs: add engineering guidelines in AGENTS.md`
  - `chore: configure local development environment`
- Keep commits small, focused, and logically independent.
- Never commit `.env`, secrets, credentials, or generated build artifacts (`target/`, `node_modules/`).
- Never push to remote automatically.

---

## 10. AI Agent Workflow & Guardrails

### Before Implementing Any Task
1. Inspect the existing codebase, `pom.xml`, `application.yml`, and Flyway migrations.
2. Understand existing conventions and identify affected files.
3. Follow the agreed modular monolith architecture and avoid unrelated changes.

### Do Not
- Rewrite the architecture or add microservices without approval.
- Introduce new dependencies without clear justification.
- Modify existing applied/committed migrations without approval.
- Delete existing work or revert unrelated changes.
- Commit or push without explicit approval.
- Hide failing tests or claim verification without running checks.
- Guess on ambiguous architectural decisions — present options and ask for approval.

### After Implementation
1. Summarize changed/created files.
2. Explain key engineering decisions.
3. List tests executed and report exact results.
4. Note any assumptions, gaps, or unresolved issues.
