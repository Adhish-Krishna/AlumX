# Repository Guidelines (`AGENTS.md`)

## Project Overview
**LinkedInProfileExtractor** is a distributed, fault-tolerant LinkedIn profile scraping and alumni data collection platform.
It accepts single or bulk LinkedIn profile URLs (including CSV import), deduplicates them, queues them reliably via a transactional outbox and Redis Streams, scrapes profile data using multiple LinkedIn accounts with ordered fallback chains, and stores normalized results in PostgreSQL for viewing and CSV export.

Refer to [architecture/LinkedIn-Extractor.png](architecture/LinkedIn-Extractor.png) and [architecture/LinkedIn-Extractor.excalidraw](architecture/LinkedIn-Extractor.excalidraw) for the system architecture, ER diagram, and API definitions.

---

## Tech Stack & Deployment Target
- **Backend:** Java 21+, Spring Boot 3.x (Maven) — **single modular monolith**
- **Frontend:** React, TypeScript, Vite
- **Event Streaming:** Redis Streams
- **Database:** PostgreSQL (Supabase in production; Docker locally)
- **Target Hosting:**
  - Frontend on **Vercel**
  - Backend monolith on an **Oracle Cloud / GCP always-free VM** (keep RAM/CPU footprint lean; avoid headless browsers)
  - Redis on **Redis Cloud** or a **sidecar Docker container**

---

## Modular Monolith Architecture (`backend/`)
The backend **must** be built as a single deployable Spring Boot application organized into strict, decoupled modules/packages with clear boundaries (no circular dependencies between modules):

1. **`api`** — REST controllers, request/DTO validation, URL normalization & deduplication, atomic writes to `alumni` (always ingested with `status = SCHEDULED`) + `outbox`, admin auth (`setup`, `login`, `logout`), CSV import/export endpoints, and status queries.
2. **`worker`** —
   - **Poller:** Only picks up `PENDING` records from PostgreSQL (using `SELECT ... FOR UPDATE SKIP LOCKED` across `alumni` / `outbox`), transitions them to `PROCESSING`, and publishes jobs to Redis Streams.
   - **Status Consumer:** Reads scraping results/status events from Redis Streams and persists normalized `alumni` (`FINISHED` or `FAILED` with `error`), `company`, and `position` updates in PostgreSQL.
3. **`scheduler`** — Paces `SCHEDULED` records (both `scheduled IS NULL` and `scheduled IS NOT NULL`) in PostgreSQL to simulate human behavior (does not publish to Redis Streams directly):
   - **Global single-record serialization invariant (IP-level safety):** Even when multiple LinkedIn accounts exist, all scraping shares the same backend IP. Never schedule or release two records to run at the same time — transition **at most one** due `SCHEDULED` record to `PENDING` at a point in time (and wait until no record is currently `PENDING` or `PROCESSING` before releasing the next).
   - **Unscheduled records (`scheduled IS NULL`):** Assigns a `scheduled` timestamp spaced by the dynamic `Settings` inter-request interval (`inter_request_interval_seconds`) after the last occupied slot (or `now`).
   - **Collision staggering (`scheduled IS NOT NULL`):** If two or more records share the same (or overlapping within `inter_request_interval_seconds`) `scheduled` timestamp, staggers them by `inter_request_interval_seconds` (e.g., `t`, `t + interval`, `t + 2*interval`) so no two records trigger at the same time.
   - **Due release:** When a `SCHEDULED` record's `scheduled` timestamp is due (`<= now`) and no other record is in flight (`PENDING` / `PROCESSING`), transitions that single record's status from `SCHEDULED -> PENDING` so the `worker` picks it up.
4. **`processor` (LinkedIn Processor)** — Strictly consumes profile jobs from Redis Streams and fetches LinkedIn profile data sequentially:
   - **No parallel multi-account scraping & no concurrent runs per account:** Never run multiple `Linked-In Accounts` concurrently (same backend IP risks IP-level LinkedIn blocks), and never process two records simultaneously on a single account.
   - Resolves the active `Routing` / `Fallback_chain`, evaluates and consumes the active account's `rate_limit` / `interval` window, and executes the LinkedIn Voyager HTTP fetch & extraction pipeline.
   - **Fallback & staggered reset rescheduling:** Moves to the next account in `Fallback_chain` *immediately* when the current account hits a rate limit or error (`rate_limit` exhausted, `429`, `999`, or `302` session rejection). If no fallback accounts are configured or all accounts in the chain are exhausted, transitions the affected records back to `SCHEDULED` starting at the next IST rate-limit reset time (e.g., 12:00 AM IST the next day for `DAY`, 12:00 AM IST on the 1st for `MONTH`), **staggered by the constant `Settings` inter-request interval** between each record (never all at the exact same reset timestamp).
5. **`core` / `shared`** — Domain entities, JPA/JDBC repositories, Flyway/Liquibase migrations, AES-GCM credential encryption, dynamic `Settings` in-memory cache (auto-reloaded on `PUT /settings/edit`), and shared exceptions.

---

## LinkedIn Scraping Reference Implementation
The `processor` module **must** replicate the scraping logic from **`D:\Personal Projects\PSG_CSE_Alumni_Website\LinkedIn-Profile-API`** in optimized Java (using `java.net.http.HttpClient` with HTTP/2 & connection pooling, Jackson, and bounded concurrency instead of Python `httpx`/`asyncio`):

- **Session & Auth (`app/linkedin/auth.py`):**
  - Requires the **full browser `Cookie` header** (a bare `li_at` triggers a 302 login redirect) and the **exact matching `User-Agent`** (replaying `li_at` with a mismatched User-Agent invalidates the session).
  - Extract unquoted `JSESSIONID` as the `csrf-token` header. Sanitize `User-Agent` to printable ASCII.
  - **Voyager HTTP Client (`app/linkedin/client.py`):**
    - Use `HttpClient.Redirect.NEVER` and restrict outbound requests carrying `Cookie`/`csrf-token` strictly to `www.linkedin.com` (never follow redirects automatically with credentials).
    - Send matching Chromium `sec-ch-ua*` client hints, `x-li-track`, and rest.li headers.
  - Preserve rest.li tuple syntax characters `(),:*~!` in `variables` query parameters, while percent-encoding colons (`%3A`) in `profileUrn`.
  - **Asymmetric error handling:**
    - `429` (Rate Limited): Back off and reschedule (`scheduled` timestamp) or rotate to the next account in the `Fallback_chain`.
    - `999` (Bot Block): Open per-account circuit breaker immediately and fail over to the next account in the `Fallback_chain`.
    - `302` to `checkpoint`/`challenge`/`login`: Mark account session rejected/inactive and fail over; never retry the same invalid session.
- **Multi-Strategy Fetch & Extraction (`app/linkedin/fetch.py`, `queryids.py`, `normalize.py`, `app/extract/*`):**
  - Fetch identity first, then profile sections with bounded concurrency (e.g., `Semaphore(3)` per account) to avoid bot signatures.
  - Fall back across endpoints (`voyager-graphql` -> `voyager-rest-profileview` -> `voyager-rest-dash`), cache discovered GraphQL `queryId`s in memory/Redis, and normalize URN references into `Alumni`, `Company`, and `Position` entities.

---

## PostgreSQL Data Model & Lifecycle
All schema changes must be managed via versioned migrations (Flyway or Liquibase). For **Supabase** deployments, enable Row Level Security (`ALTER TABLE ... ENABLE ROW LEVEL SECURITY`) with deny-all policies for `anon`/`authenticated` (or isolate tables in a non-exposed schema) so PostgREST never exposes internal tables. Core tables from the design:
- `admin` (`id` PK [enforced single-row at DB level, e.g., `CHECK (id = 1)`], `user_name` UNQ, `password` [BCrypt/Argon2 hash], `created_at`, `updated_at`)
- `linked_in_accounts` (`id` PK, `name` UNQ, `cookie` NOT NULL [encrypted], `user_agent` NOT NULL [encrypted], `rate_limit` NOT NULL, `interval` NOT NULL, `created_at`, `updated_at`)
  - **Rate-Limit Window Semantics (`Asia/Kolkata` / IST):** `rate_limit` is an integer cap and `interval` is an enum (`SECOND`, `MINUTE`, `HOUR`, `DAY`, `MONTH`). Evaluation uses **calendar-aligned fixed windows in IST (`ZoneId.of("Asia/Kolkata")`)** (12-hour IST clock semantics):
    - `SECOND` / `MINUTE` / `HOUR`: resets at the start of the next second, minute, or hour in IST.
    - `DAY`: resets at **12:00 AM IST the next day** (e.g., if 25 of 30 are consumed on Nov 14 at 3:00 PM IST, the remaining 5 are usable until 11:59:59 PM IST and the limit resets on Nov 15 at 12:00 AM IST).
    - `MONTH`: resets at **12:00 AM IST on the 1st of the next month** (e.g., Nov 14 resets on Dec 1 at 12:00 AM IST).
- `alumni` (`url` PK [stores only the LinkedIn username/slug, e.g., `john-doe`; full URL `https://www.linkedin.com/in/<username>` is constructed from it], `name`, `profile_pic` NULLABLE, `education`, `year`, `psg_cse` BOOLEAN [populated by `processor`], `status` NOT NULL, `scheduled` NULLABLE, `error` NULLABLE)
  - **`status` Enum & Lifecycle:** `PENDING`, `PROCESSING`, `FINISHED`, `FAILED`, `SCHEDULED`
    - `SCHEDULED`: Initial state on ingestion (and for rate-limit/backoff reschedules). `scheduler` assigns the default `Settings` interval if `scheduled` is null, and transitions due records to `PENDING`.
    - `PENDING`: Ready for pickup by `worker` (from `scheduler` release or manual/retry reset of a `FAILED` record), not yet published to Redis Streams.
    - `PROCESSING`: Claimed by `worker` and published to Redis Streams (in flight).
    - `FINISHED`: Profile data collected and saved in PostgreSQL.
    - `FAILED`: Scraping failed; failure message stored in `alumni.error` (nullable). Can be retried by resetting `status` to `PENDING` so `worker` picks it up again.
    - **Transitions:** `SCHEDULED -> PENDING -> PROCESSING -> FINISHED | FAILED` (and `FAILED -> PENDING` on retry; processor exhaustion/backoff may also transition back to `SCHEDULED`).
  - Note: Extract and canonicalize the LinkedIn username/slug (`^[A-Za-z0-9-]+$`) from incoming URLs before insert/lookup so deduplication is consistent, and use that username slug for `{id}` in `/profile/{id}` and `/profile/{id}/retry`. Fields populated only after scraping (`name`, `education`, `year`, `psg_cse`) should handle pre-scrape pending states cleanly. Sanitize `alumni.error` to safe error codes/summaries (never raw HTTP headers, cookies, or stack traces).
- `notes` (`id` PK, `url` FK -> `alumni.url`, `note` NOT NULL)
- `company` (`id` PK, `name` NOT NULL, `logo` NULLABLE)
- `position` (`id` PK, `url` FK -> `alumni.url`, `company_id` FK -> `company.id`, `position` NOT NULL)
- `routing` (`id` PK, `name` UNQ, `created_at`, `updated_at`)
- `fallback_chain` (`id` PK, `account_id` FK -> `linked_in_accounts.id`, `routing_id` FK -> `routing.id`, `position` NOT NULL)
- `settings` (`id` PK, `name` UNQ, `value`, `created_at`, `updated_at`)
- `outbox` (transactional outbox table written atomically with `alumni` during `POST /ingest` and `POST /ingest/batch`)

---

## API Contract
Implement and keep aligned with the architecture diagram:
- **Ingestion:** `POST /ingest`, `POST /ingest/batch` (deduplicate by canonical LinkedIn URL; ignore or return existing status for duplicates)
- **Profiles:** `GET /profile?limit=25` (paginated; returns a JSON array of alumni objects with `Name`, `Profile Pic`, `Latest Company`, `Latest Position`, `Education`, `PSG CSE`, `PSG Year`, `LinkedIn URL` [constructed from `alumni.url`], and `notes` so an external alumni display frontend can consume it directly), `GET /profile/{id}` (detailed profile with positions/companies), `POST /profile/{id}/retry` (retry a single `FAILED` profile), `POST /profile/retry` (bulk retry `FAILED` profiles by URL list or all failed; resets `status` to `PENDING` and clears `error`)
- **LinkedIn Accounts:** `POST /account/add`, `PUT /account/edit` (`cookie` optional on edit; preserve existing encrypted cookie if omitted), `GET /account`, `DELETE /account/delete`
- **Fallback Routing Chains:** `POST /routing/create`, `PUT /routing/edit`, `GET /routing`, `DELETE /routing/delete` (**single-chain rule for now:** although the schema supports multiple `routing` rows, only **one** routing chain may exist at a time; `POST /routing/create` must reject creation if one already exists)
- **Settings:** `GET /settings`, `PUT /settings/edit` (triggers in-memory reload across backend modules)
- **Admin Auth:** `POST /auth/setup` (only permitted when no admin exists), `POST /auth/login`, `POST /auth/logout`

---

## Input & Data Validation (Zero Unvalidated Input)
Nothing enters the system without validation. Every payload, query parameter, and CSV row arriving at the `api` module **must** be strictly validated before any business logic or database write:
- **Enforce at the boundary:** Use Jakarta Bean Validation (`@Valid`, `@NotBlank`, `@Pattern`, `@Min`/`@Max`, custom validators) on all request DTOs and controller parameters, plus explicit domain validation in services, returning structured `400 Bad Request` errors via `@RestControllerAdvice`.
- **Auth (`user_name`, `password`):** Validate non-blank, allowed username format/length, and minimum password strength/length rules.
- **LinkedIn URLs (`/ingest`, `/ingest/batch`, CSV):** Parse with `java.net.URI` (reject userinfo `@`, non-`https`, custom ports), exact-match host `www.linkedin.com` / `linkedin.com` and path `^/in/[A-Za-z0-9-]+/?$`, and extract/canonicalize the LinkedIn username slug (`alumni.url`) before deduplication. Enforce batch size, CSV max file size, row count, and UTF-8/MIME bounds.
- **LinkedIn Accounts (`/account/add`, `/account/edit`):** Validate non-empty `name`, `cookie` (printable ASCII `0x20`–`0x7E` with no CR/LF/NUL, max-length bounded, containing `li_at` and `JSESSIONID`; optional on edit), printable-ASCII `user_agent` (length-bounded), positive `rate_limit`, and valid `interval` enum (`SECOND`, `MINUTE`, `HOUR`, `DAY`, `MONTH`).
- **Routing & Settings (`/routing/*`, `/settings/edit`):** Validate non-empty routing names, enforce the single-routing-chain limit on `POST /routing/create`, valid/unique account positions in `fallback_chain`, and typed/allowlisted `settings` keys and value ranges (e.g., positive inter-request interval, no arbitrary unvalidated keys).
- **Queries (`GET /profile?limit=25`):** Validate and clamp pagination bounds (`limit` max e.g. `100`, cursor/page) and path IDs. Stream CSV exports and neutralize formula-injection prefixes (`=`, `+`, `-`, `@`, `\t`, `\r`).

---

## Security & Credential Rules
- **Single Admin Auth (DB-Enforced) & JWT Cookie + Redis Sessions:** Enforce the single-admin constraint at the database level (`CHECK (id = 1)`), reject `POST /auth/setup` once an admin exists, and rate-limit `/auth/login` and `/auth/setup` via Redis. Use **JWT stored in `HttpOnly`, `Secure`, `SameSite=None` (for cross-origin Vercel -> VM) cookies** with CSRF protection, backed by **Redis session/token storage** so `POST /auth/logout` immediately revokes the session.
- **CORS & Endpoint Lockdown:** Restrict admin endpoint CORS (`ALLOWED_ORIGINS`) strictly to the admin Vercel frontend URL (plus local dev origin in non-prod). Restrict `GET /profile` CORS to a separate env-configured origin (`ALUMNI_FRONTEND_ORIGIN`, plus `ALLOWED_ORIGINS` for the admin UI) so only the authorized alumni display site can read it cross-origin. Lock down `/actuator/**` (expose only `/actuator/health` unauthenticated). Require TLS for production PostgreSQL (`sslmode=require`) and Redis (`rediss://` + auth), and bound Redis Streams with `MAXLEN ~`.
- **Encryption at Rest:** Encrypt all stored credentials in `linked_in_accounts` (`cookie`, `user_agent`) and any sensitive `settings` with AES-256-GCM using a master key from environment variables, a fresh 96-bit `SecureRandom` IV per write, key-versioned format (`v1:<iv>:<ciphertext+tag>`), and row-bound AAD.
- **Zero Secret Leakage & XSS Safety:** Once saved, credentials (`cookie`, `password`) **must never** be returned in any API response (`GET /account`, error payloads) or written to logs. Ban `dangerouslySetInnerHTML` on scraped data and allowlist `https://` URLs for `profile_pic` and `company.logo`.
- Never commit `.env` files, cookies, or master keys; keep `.env.example` updated.

---

## Coding Style & Engineering Conventions
- **Backend (Java):**
  - Use constructor injection with `private final` fields; avoid **field** `@Autowired`. (In Spring Boot, a single constructor is injected automatically without `@Autowired`, or you may place `@Autowired` on the constructor / use Lombok `@RequiredArgsConstructor` — Spring still manages the full bean lifecycle and object graph.)
  - Keep controllers thin (validation + HTTP mapping only); put business logic in focused services.
  - Use Java `record`s for DTOs/events and `Optional` or explicit domain exceptions with a global `@RestControllerAdvice` error handler.
  - Use virtual threads / bounded executors thoughtfully; never block Redis Stream consumers indefinitely without graceful shutdown.
- **Frontend (React + TypeScript + Vite):**
  - Strict TypeScript (`strict: true`); centralize API types and client calls in `src/types/` and `src/api/`.
  - Support a dual **dark and light theme** with **`blue-600`** from Tailwind CSS as the primary accent color, and build UI with standard **shadcn/ui** components.
  - Make bulk CSV upload, status tracking, and CSV export fast and intuitive.
  - Never store or display raw LinkedIn cookies after submission.

---

## Testing & Verification Guidelines
Every new feature, bug fix, or schema change **must** include tests:
- **Backend Unit Tests (JUnit 5 + Mockito + AssertJ):**
  - Test URL canonicalization/deduplication, strict DTO/domain input validation (invalid URLs, weak/blank auth fields, malformed cookies/settings, pagination bounds), fallback chain ordering, processor rate-limit/interval enforcement (including IST calendar-aligned `DAY` and `MONTH` 12:00 AM reset boundaries), scheduler backoff calculations, AES encryption/decryption, and Voyager JSON extraction.
  - Port JSON response fixtures from `D:\Personal Projects\PSG_CSE_Alumni_Website\LinkedIn-Profile-API\tests\fixtures\` and test the Java Voyager client against `MockWebServer` / `WireMock`.
- **Backend Integration Tests (Spring Boot Test + Testcontainers):**
  - Use Testcontainers for **PostgreSQL** and **Redis** to verify atomic `alumni` + `outbox` ingestion, `SKIP LOCKED` outbox polling, Redis Streams consumption, and API auth/security rules.
- **Frontend Tests (Vitest + React Testing Library):**
  - Test CSV parsing/import validation, settings form behavior, routing chain editor, and auth flows.
- **Local Packaging & Dev:**
  - Provide a root `docker-compose.yml` (PostgreSQL + Redis + Backend + Frontend) so the full stack starts reliably on any machine with one command.
