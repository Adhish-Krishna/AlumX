<p align="center">
  <img src="frontend/public/logo.svg" alt="AlumX logo" width="72" height="72" />
</p>

<h1 align="center">AlumX — LinkedIn Profile Extractor</h1>

<p align="center">
  Distributed LinkedIn profile collection and alumni data platform.<br />
  Spring Boot modular monolith · React + Vite admin dashboard · Chrome/Zen MV3 worker extension · PostgreSQL
</p>

---

## Architecture

- **Backend (`src/`):** Java 21 + Spring Boot (Maven) single deployable monolith with Flyway migrations and PostgreSQL-backed sessions, rate limits, and distributed leases.
- **Admin Dashboard (`frontend/`):** React, TypeScript, Vite, Tailwind CSS v4, and Animate UI for ingestion, profile review, notes CRUD, worker management, settings, and CSV export.
- **Worker Extension (`extension/`):** Chrome / Zen (Firefox) MV3 browser extension that leases one due profile at a time, extracts data using a logged-in LinkedIn tab, and submits normalized results back to the server.

---

## Database Setup (PostgreSQL — Self-Hosted or Supabase)

Flyway automatically creates all tables, RLS policies, and indexes (`V1__init.sql`, `V2__search_indexes.sql`, `V3__public_year_asc_indexes.sql`) on first backend startup.

Before starting the backend against a **fresh** PostgreSQL database (self-hosted or Supabase), run this one-time setup as an admin/superuser (`postgres`):

```sql
-- 1. Ensure the extensions schema exists and enable pg_trgm (fast substring ILIKE search)
--    On Supabase, you can alternatively toggle pg_trgm on under Database -> Extensions.
CREATE SCHEMA IF NOT EXISTS extensions;
CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA extensions;

-- 2. Only needed if the backend connects with a dedicated app role (e.g. alumx_app) instead of postgres:
GRANT USAGE ON SCHEMA extensions TO <your_app_role>;
GRANT USAGE, CREATE ON SCHEMA public TO <your_app_role>;
```

- **Connecting as `postgres`:** Step 1 is sufficient (on Supabase, enabling `pg_trgm` in the Dashboard does the same thing).
- **Connecting as a dedicated app role (recommended):** Set `SUPABASE_DB_USER` to that role name and run both steps 1 and 2.
- **Supabase pooler note:** Run migrations over the direct or session pooler connection (port `5432`), not transaction pooler mode, since Flyway uses advisory locks. If connecting through the transaction pooler (port `6543`) at runtime, append `&prepareThreshold=0` to `SUPABASE_JDBC_EXTRA`.

---

## Local Development

### 1. Environment Variables

Copy `.env.example` to `.env` and fill in your values (never commit `.env`):

```powershell
Copy-Item .env.example .env
```

See [.env.example](.env.example) for all backend variables (`SUPABASE_DB_*`, `JWT_SECRET`, `ALLOWED_ORIGINS`, `ALUMNI_FRONTEND_ORIGIN`, etc.).

### 2. Backend

Load `.env` into your shell (PowerShell) and start Spring Boot:

```powershell
Get-Content .env | Where-Object { $_ -match '^\s*[^#].*=' } | ForEach-Object {
  $name, $value = $_ -split '=', 2
  [Environment]::SetEnvironmentVariable($name.Trim(), $value.Trim(), 'Process')
}
.\mvnw.cmd spring-boot:run
```

### 3. Admin Frontend

```powershell
cd frontend
npm install
npm run dev
```

### 4. Browser Worker Extension

Load the `extension/` folder as an unpacked extension in Chrome or Zen/Firefox, then pair it using the **Server URL** and an **Invite Code** created in the admin dashboard.

---

## Key API Endpoints

### Public (CORS via `ALUMNI_FRONTEND_ORIGIN`)
- `GET /profile?page=0&limit=25&matched=true&yearFrom=&yearTo=` — paginated `FINISHED` alumni grouped by `year` (`ASC NULLS LAST`).
- `GET /profile/search?q=&name=&company=&position=&education=&year=&yearFrom=&yearTo=&matched=&page=0&limit=25` — trigram-indexed public search returning year-grouped results.
- `GET /profile/stats?matched=true` — summary counts (`total`, `companyCount`, `minYear`, `maxYear`, `decades`).

### Admin (Authenticated via HttpOnly JWT Cookie + CSRF)
- `GET /profile/admin?page=0&limit=25&status=&matched=` — paginated admin list with global tab counts.
- `GET /profile/admin/search?q=&name=&company=&position=&education=&year=&status=&matched=&page=0&limit=25` — search across all statuses (including slug).
- `POST /ingest`, `POST /ingest/batch`, `POST /ingest/csv` — ingest and deduplicate LinkedIn profile URLs.
- `PATCH /profile/{id}/filter`, `POST /profile/{id}/retry`, `POST /profile/retry`, `DELETE /profile/{id}`, `GET /profile/export`.
- `GET|POST /profile/{id}/notes`, `PUT|DELETE /profile/{id}/notes/{noteId}` — notes CRUD.
- `GET /workers`, `POST /workers/invites`, `DELETE /workers/invites/{inviteId}`, `DELETE /workers/{workerId}`.
- `GET /settings`, `PUT /settings/edit`.

---

## Verification

```powershell
# Backend tests
.\mvnw.cmd test

# Frontend checks
cd frontend
npx vitest run
npm run build
npm run lint

# Extension syntax checks
node --check extension/background.js
node --check extension/popup.js
node --check extension/tab-extractor.js
```
