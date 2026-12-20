# Repository Guidelines (`AGENTS.md`)

## Project Overview
**LinkedInProfileExtractor (AlumX)** is a distributed LinkedIn profile collection and alumni data platform.
It accepts single or bulk LinkedIn profile URLs (including CSV import), deduplicates them, stores them in PostgreSQL, and coordinates a pool of student browser extensions (`extension/`) that pull due profiles one at a time, read profile data directly from a logged-in LinkedIn tab, and submit normalized results back to PostgreSQL for review, notes management, and CSV export.

---

## Tech Stack & Deployment Target
- **Backend:** Java 21+, Spring Boot (Maven) — **single modular monolith** (`api` + `core`)
- **Frontend:** React, TypeScript, Vite, Tailwind CSS v4, **Animate UI** (`@animate-ui/react`), Radix UI (`radix-ui`)
- **Worker Extension:** Chrome / Zen (Firefox) MV3 browser extension (`extension/`)
- **Database:** PostgreSQL (Supabase in production; Docker locally)
- **Target Hosting:**
  - Frontend on **Vercel**
  - Backend monolith on a lightweight VM (e.g., Oracle Cloud / GCP free tier)
  - Database on **Supabase** (or self-hosted PostgreSQL)

---

## Backend Architecture (`src/main/java/...`)
Single deployable Spring Boot application with clear package boundaries:

1. **`api`:**
   - REST controllers, Jakarta Bean Validation DTOs, global `@RestControllerAdvice` error handler.
   - **Auth:** Single-admin auth (`CHECK (id = 1)`) with JWT stored in `HttpOnly`, `Secure`, `SameSite=None` cookies and CSRF protection. Sessions (`admin_sessions`) and auth rate limits (`auth_rate_limits`) live in PostgreSQL.
   - **Ingestion:** `POST /ingest`, `POST /ingest/batch`, `POST /ingest/csv` — canonicalizes slugs (`^[A-Za-z0-9-]+$`), deduplicates, and writes `alumni` rows directly with `status = SCHEDULED` (plus optional admin-only `notes`).
   - **Profiles:** `GET /profile` (public paginated `FINISHED` profiles), `GET /profile/admin`, `GET /profile/{id}`, `PATCH /profile/{id}/filter` (manual override), `DELETE /profile/{id}`, `GET /profile/export` (streaming CSV with formula-injection neutralization).
   - **Retry:** `POST /profile/{id}/retry` allows retrying both `FAILED` and `FINISHED` profiles (resets to `SCHEDULED`, clears error & retry count); `POST /profile/retry` handles bulk retry of `FAILED` profiles.
   - **Notes-only CRUD:** `GET /profile/{id}/notes`, `POST /profile/{id}/notes`, `PUT /profile/{id}/notes/{noteId}`, `DELETE /profile/{id}/notes/{noteId}` (multiple notes per alumni; verifies note ownership; no other alumni fields are editable via admin API).
   - **Workers (Admin):** `GET /workers`, `POST /workers/invites`, `DELETE /workers/invites/{inviteId}`, `DELETE /workers/{workerId}` (sets `REVOKED` and releases active leases).
   - **Workers (Extension):**
     - `POST /worker/register` — consumes a one-time invite code, creates a worker using the admin-assigned `invite.label`, and returns a Bearer token (stored only as a SHA-256 hash).
     - `POST /worker/lease` — authenticates Bearer token, enforces per-worker IST daily cap (`worker_daily_usage`), enforces same-IP cooldown (`worker_same_ip_cooldown_seconds`), atomically picks one due `SCHEDULED` row via `FOR UPDATE SKIP LOCKED`, creates a `profile_leases` row, sets `PROCESSING`, and increments `leased_count`. Returns `204` with `X-Alumx-Limit-Reached: true` when capped.
     - `POST /worker/submit` — validates active lease ownership. On `RATE_LIMITED` / `BLOCKED` / `SESSION_REJECTED`, marks worker `BLOCKED` and returns the profile to `SCHEDULED`. On `FAILED` / `NOT_FOUND`, retries up to `max_profile_retries` (+60s) or marks `FAILED`. On `FINISHED`, validates `https://` URLs, evaluates the global `ProfileFilter` (respecting `filter_manual_override`), replaces existing `position` rows (never duplicating), saves normalized `company` + `position` data (never touches `notes`), and deletes the lease.
     - `POST /worker/disconnect` — marks the worker `DISCONNECTED`, releases any active lease, and persists historical usage data. Disconnected and revoked tokens are rejected on subsequent calls.
   - **Lease Recovery (`LeaseExpiryJob`):** Periodically releases expired `profile_leases` back to `SCHEDULED`.
   - **Settings:** `GET /settings`, `PUT /settings/edit` — persists settings and immediately reloads the in-memory `SettingsCacheService`.
2. **`core`:**
   - JPA entities, repositories, Flyway migrations (consolidated `V1__init.sql` baseline), `ProfileFilterEvaluator`, `SettingsCacheService`, and shared exceptions.

---

## Distributed Browser Extension (`extension/`)
- Uses the **hybrid real-browser method**:
  1. Pulls a job slug from `POST /worker/lease`.
  2. Opens `https://www.linkedin.com/in/<slug>/` in a single quiet background tab (`active: false`).
  3. Checks URL for login/checkpoint/challenge redirects (`SESSION_REJECTED`).
  4. Runs `tab-extractor.js` inside the tab: fetches Voyager Dash endpoints using the browser's live `same-origin` session and `JSESSIONID` cookie, with embedded JSON (`<code>`) and rendered DOM fallbacks.
  5. Immediately stops and blocks the worker on HTTP `429`, `999`, `401`, or `403` (never silently falls back to DOM).
  6. Submits to `POST /worker/submit` and always closes the temporary tab.
- Setup accepts **Server URL** and **Invite Code** only (worker name is set by the admin when creating the invite).
- Random local pause between profiles (`minPauseSec`–`maxPauseSec`); on `X-Alumx-Limit-Reached: true`, sleeps **3 minutes** before re-checking so mid-day limit increases are picked up quickly.
- On **Disconnect**, calls `POST /worker/disconnect` (best-effort) before clearing local storage.
- Automatically resumes on browser startup (`chrome.runtime.onStartup`).

---

## PostgreSQL Data Model & Lifecycle
All schema changes must go through versioned Flyway migrations. For **Supabase**, enable Row Level Security (`ALTER TABLE ... ENABLE ROW LEVEL SECURITY`) with deny-all policies for `anon`/`authenticated`.

- `admin` (`id` PK `CHECK (id = 1)`, `user_name` UNQ, `password` BCrypt/Argon2 hash)
- `admin_sessions` (`id` PK, `admin_id` FK, `expires_at`, `revoked_at`, `created_at`)
- `auth_rate_limits` (`key` PK, `attempts`, `window_reset_at`)
- `workers` (`id` PK, `name`, `token_hash` UNQ, `status` IN `ACTIVE|PAUSED|BLOCKED|DISCONNECTED|REVOKED`, `last_ip`, `last_seen_at`, `created_at`)
- `worker_invites` (`id` PK, `label`, `code_hash` UNQ, `expires_at`, `used_at`, `created_at`)
- `worker_daily_usage` (`(worker_id, usage_date)` PK, `leased_count` — calendar-day aligned to **`Asia/Kolkata` / IST**, resets at **12:00 AM IST**)
- `profile_leases` (`url` PK FK -> `alumni.url`, `worker_id` FK -> `workers.id`, `leased_at`, `expires_at`)
- `alumni` (`url` PK [canonical slug], `name`, `profile_pic`, `education`, `year`, `filter_matched` BOOLEAN, `filter_manual_override` BOOLEAN, `status`, `scheduled`, `error`, `retry_count`, `created_at`, `updated_at`)
  - **Lifecycle:** `SCHEDULED -> PROCESSING -> FINISHED | FAILED` (`FAILED -> SCHEDULED` and `FINISHED -> SCHEDULED` on retry). `PENDING` stays in the DB constraint only and is not shown in the UI.
- `notes` (`id` PK, `url` FK -> `alumni.url`, `note`, `created_at`)
- `company` (`id` PK, `name`, `logo`)
- `position` (`id` PK, `url` FK -> `alumni.url`, `company_id` FK -> `company.id`, `position`, `is_latest`)
- `settings` (`id` PK, `name` UNQ, `value`, `created_at`, `updated_at`)

---

## Frontend Rules (`frontend/`)
- **Always use Animate UI (`@animate-ui/react`) components** instead of standard shadcn/ui components whenever available (e.g., `Tabs`, `Dialog`, `Sheet`, `Checkbox`, `Switch`, `Tooltip`).
- **Always use Animate UI animated Lucide icons** (`@animate-ui/react/icons`, https://animate-ui.com/docs/icons/lucide-icons) instead of static `lucide-react` icons where available, with subtle hover animations kept consistent across screens.
- **Always show a visual `EmptyState` illustration** (`src/components/ui/empty-state.tsx`) whenever any table or tab has no data. Never show plain text alone.
- **Never use standard browser scrollbars.** Wrap scrollable tables, drawers, lists, and overflow containers in the shared Radix UI **`ScrollArea`** component (`src/components/ui/scroll-area.tsx`), and keep matching subtle theme scrollbar rules in `src/index.css` for full-page fallback.
- **Use background auto-polling instead of manual Refresh buttons** on live pages (`ProfilesPage`, `WorkersPage`) via `usePolling`, pausing automatically when the browser tab is hidden.
- **Consistent theme & animation:** Dual dark/light theme with the lime accent, strict TypeScript (`strict: true`), centralized API types/clients in `src/types/` and `src/api/`, and zero `dangerouslySetInnerHTML` on scraped data. Allowlist `https://` URLs for `profile_pic` and `company.logo`.

---

## Coding Style & Security Conventions
- **Backend (Java):**
  - Constructor injection with `private final` fields (no field `@Autowired`).
  - Thin controllers (validation + HTTP mapping only); business logic in focused services.
  - Use Java `record`s for DTOs and validate all inputs strictly at the boundary.
  - Never leak raw cookies, tokens, passwords, or stack traces in API responses or logs.
- **Never commit** `.env` files, cookies, tokens, or master keys; keep `.env.example` aligned with `application.yml`.

---

## Testing & Verification Guidelines
- **Backend:** JUnit 5 + Mockito + AssertJ unit/slice tests (`mvn test`). Cover URL canonicalization, filter evaluation, retry (`FAILED` and `FINISHED`), notes CRUD ownership, worker lease/cooldown/IST daily cap, `DISCONNECTED` cleanup, and position replacement on re-scrape.
- **Frontend:** Vitest + React Testing Library (`npx vitest run`), plus `npm run build` (`tsc -b && vite build`) and `npm run lint` (`oxlint`).
- **Extension:** `node --check` on `background.js`, `popup.js`, and `tab-extractor.js`.
