#!/usr/bin/env python3
"""
Import pre-scraped alumni data from psg_cse_alumni.csv into PostgreSQL.

Targets tables: alumni, company, position, notes (no outbox events created).

Features:
- Safe by default: runs in dry-run mode unless --apply is passed.
- Reads DB connection from --database-url, DATABASE_URL, or DB_HOST/DB_PORT/DB_NAME/DB_USER/DB_PASSWORD
  (also parses a local .env file if present, without hardcoding any credentials).
- Normalizes LinkedIn URLs across www.linkedin.com and regional subdomains (e.g. in.linkedin.com),
  stripping extra path segments like /de or trailing slashes.
- Picks the latest (last) occurrence when duplicate LinkedIn slugs exist in the CSV.
- Carefully splits ONLY true multi-company / multi-position rows while preserving real commas inside
  single company names (e.g. "Indian Institute of Technology, Palakkad") and job titles
  (e.g. "Director, Software Engineering").
- Deduplicates companies case-insensitively (trimmed) and skips position rows when company is empty.
- Runs inside a single transaction and is idempotent on re-run.
"""

from __future__ import annotations

import argparse
import csv
import os
import re
import sys
import urllib.parse
import uuid
from dataclasses import dataclass, field
from pathlib import Path

DEFAULT_CSV_PATH = r"D:\Personal Projects\PSG_CSE_Alumni_Website\Website\public\data\psg_cse_alumni.csv"

# Companies that genuinely contain a comma in their name (do NOT split on comma).
SINGLE_COMPANIES_WITH_COMMA = {
    "government engineering college, sreekrishnapuram",
    "indian institute of technology, palakkad",
}

# Explicit (normalized company, raw position) entries that represent multiple distinct roles
# at a single company. Everything else with a comma in position (e.g. "Director, Software Engineering")
# is treated as a single role title.
MULTI_POSITION_ALLOWLIST: set[tuple[str, str]] = {
    ("bhp - accenture", "Full Stack LLM Development Specialist,Data Engineering Senior Analyst"),
    ("accenture", "Senior Analyst,Team Lead"),
    (
        "psg college of technology",
        "Head- Department CSE,Director - PSG- AI Consortium,Profssor In-charge Dr. GRD Memorial Library,Professor",
    ),
}

# Preferred canonical casing for known case-duplicate company names.
COMPANY_CANONICAL_NAMES: dict[str, str] = {
    "psg college of technology": "PSG College of Technology",
    "cognizant technology solutions": "Cognizant Technology Solutions",
}

SLUG_PATTERN = re.compile(r"^/in/([A-Za-z0-9-]+)(?:/.*)?$")
YEAR_PATTERN = re.compile(r"^\d{4}$")


@dataclass
class ParsedRole:
    company: str
    position: str
    is_latest: bool


@dataclass
class ParsedAlumniRecord:
    slug: str
    name: str | None
    profile_pic: str | None
    education: str | None
    year: int | None
    filter_matched: bool | None
    roles: list[ParsedRole] = field(default_factory=list)
    notes: list[str] = field(default_factory=list)
    source_row: int = 0


def normalize_slug(raw_url: str) -> str | None:
    url = raw_url.strip()
    if not url:
        return None
    parsed = urllib.parse.urlparse(url)
    if parsed.scheme.lower() != "https":
        return None
    host = parsed.netloc.lower()
    if not (host == "linkedin.com" or host.endswith(".linkedin.com")):
        return None
    match = SLUG_PATTERN.match(parsed.path)
    if not match:
        return None
    return match.group(1).lower()


def normalize_company_name(name: str) -> str:
    cleaned = re.sub(r"\s+", " ", name.strip())
    return COMPANY_CANONICAL_NAMES.get(cleaned.lower(), cleaned)


def parse_filter(raw: str) -> bool | None:
    val = raw.strip().lower()
    if val in ("yes", "yea", "true", "1"):
        return True
    if val in ("no", "false", "0"):
        return False
    return None


def parse_year(raw: str) -> int | None:
    val = raw.strip()
    if YEAR_PATTERN.fullmatch(val):
        return int(val)
    return None


def parse_profile_pic(raw: str) -> str | None:
    val = raw.strip()
    return val if val.startswith("https://") else None


def parse_roles(raw_company: str, raw_position: str) -> list[ParsedRole]:
    company_str = raw_company.strip()
    position_str = raw_position.strip()

    # Positions depend on company; skip if either is empty.
    if not company_str or not position_str:
        return []

    company_lower = company_str.lower()

    # Case 1: Single company whose name contains a comma.
    if company_lower in SINGLE_COMPANIES_WITH_COMMA:
        return [ParsedRole(company=normalize_company_name(company_str), position=position_str, is_latest=True)]

    # Case 2: Multiple companies separated by commas (with matching comma-separated positions).
    if "," in company_str:
        companies = [normalize_company_name(c) for c in company_str.split(",") if c.strip()]
        positions = [p.strip() for p in position_str.split(",") if p.strip()]
        if len(companies) == len(positions) and len(companies) > 1:
            return [
                ParsedRole(company=comp, position=pos, is_latest=(idx == 0))
                for idx, (comp, pos) in enumerate(zip(companies, positions))
            ]
        # Fallback if counts do not align: keep intact as one entry.
        return [ParsedRole(company=normalize_company_name(company_str), position=position_str, is_latest=True)]

    # Case 3: Single company with an explicit multi-position value.
    normalized_company = normalize_company_name(company_str)
    if (normalized_company.lower(), position_str) in MULTI_POSITION_ALLOWLIST:
        positions = [p.strip() for p in position_str.split(",") if p.strip()]
        return [
            ParsedRole(company=normalized_company, position=pos, is_latest=(idx == 0))
            for idx, pos in enumerate(positions)
        ]

    # Case 4: Normal single company + single position (commas in title preserved).
    return [ParsedRole(company=normalized_company, position=position_str, is_latest=True)]


def parse_csv(csv_path: Path) -> tuple[list[ParsedAlumniRecord], dict[str, int]]:
    stats = {
        "total_rows": 0,
        "skipped_invalid_url": 0,
        "duplicates_overridden": 0,
        "skipped_positions_no_company": 0,
        "multi_role_records": 0,
        "total_positions": 0,
        "total_notes": 0,
        "unique_companies": 0,
    }
    by_slug: dict[str, ParsedAlumniRecord] = {}

    with csv_path.open("r", encoding="utf-8-sig", newline="") as f:
        reader = csv.DictReader(f)
        required = {"Name", "Profile Pic", "Latest Company", "Latest Position", "Education", "Filter", "Year", "LinkedIn URL", "notes"}
        missing = required - set(reader.fieldnames or [])
        if missing:
            raise ValueError(f"CSV is missing expected columns: {sorted(missing)}")

        for row_num, row in enumerate(reader, start=2):
            stats["total_rows"] += 1
            slug = normalize_slug(row.get("LinkedIn URL") or "")
            if not slug:
                stats["skipped_invalid_url"] += 1
                print(f"[warn] Row {row_num}: invalid LinkedIn URL {row.get('LinkedIn URL')!r}, skipping")
                continue

            raw_company = (row.get("Latest Company") or "").strip()
            raw_pos = (row.get("Latest Position") or "").strip()
            roles = parse_roles(raw_company, raw_pos)

            name = (row.get("Name") or "").strip() or None
            education = (row.get("Education") or "").strip() or None
            note_val = (row.get("notes") or "").strip()
            notes = [note_val] if note_val else []

            if slug in by_slug:
                stats["duplicates_overridden"] += 1

            # Latest (last) occurrence wins.
            by_slug[slug] = ParsedAlumniRecord(
                slug=slug,
                name=name,
                profile_pic=parse_profile_pic(row.get("Profile Pic") or ""),
                education=education,
                year=parse_year(row.get("Year") or ""),
                filter_matched=parse_filter(row.get("Filter") or ""),
                roles=roles,
                notes=notes,
                source_row=row_num,
            )

    records = list(by_slug.values())
    companies_seen: set[str] = set()
    for rec in records:
        if not rec.roles:
            stats["skipped_positions_no_company"] += 1
        elif len(rec.roles) > 1:
            stats["multi_role_records"] += 1
        stats["total_positions"] += len(rec.roles)
        stats["total_notes"] += len(rec.notes)
        for role in rec.roles:
            companies_seen.add(role.company.lower())
    stats["unique_companies"] = len(companies_seen)
    return records, stats


def load_dotenv(env_path: Path) -> None:
    if not env_path.is_file():
        return
    for raw_line in env_path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, val = line.split("=", 1)
        key = key.strip()
        val = val.strip().strip('"').strip("'")
        os.environ.setdefault(key, val)


def resolve_database_url(explicit: str | None) -> str:
    if explicit:
        return explicit
    load_dotenv(Path(__file__).resolve().parent.parent / ".env")
    for env_key in ("DATABASE_URL", "SPRING_DATASOURCE_URL"):
        val = os.environ.get(env_key, "").strip()
        if val:
            if val.startswith("jdbc:"):
                val = val[len("jdbc:") :]
            return val
    host = os.environ.get("DB_HOST", "localhost")
    port = os.environ.get("DB_PORT", "5432")
    name = os.environ.get("DB_NAME", "")
    user = os.environ.get("DB_USER") or os.environ.get("SPRING_DATASOURCE_USERNAME", "")
    password = os.environ.get("DB_PASSWORD") or os.environ.get("SPRING_DATASOURCE_PASSWORD", "")
    if not name or not user:
        raise RuntimeError(
            "Database connection not configured. Pass --database-url or set DATABASE_URL / DB_NAME + DB_USER + DB_PASSWORD."
        )
    encoded_user = urllib.parse.quote(user, safe="")
    encoded_pass = urllib.parse.quote(password, safe="")
    return f"postgresql://{encoded_user}:{encoded_pass}@{host}:{port}/{name}"


def connect_postgres(dsn: str):
    try:
        import psycopg  # type: ignore

        return psycopg.connect(dsn)
    except ImportError:
        try:
            import psycopg2  # type: ignore

            return psycopg2.connect(dsn)
        except ImportError as exc:
            raise RuntimeError(
                "Neither 'psycopg' nor 'psycopg2' is installed. Install one with: pip install psycopg[binary]"
            ) from exc


def apply_records(records: list[ParsedAlumniRecord], dsn: str) -> dict[str, int]:
    db_stats = {
        "alumni_upserted": 0,
        "companies_inserted": 0,
        "companies_reused": 0,
        "positions_inserted": 0,
        "notes_inserted": 0,
    }

    conn = connect_postgres(dsn)
    try:
        with conn:
            with conn.cursor() as cur:
                # Cache existing companies by lowercase trimmed name.
                company_cache: dict[str, str] = {}
                cur.execute("SELECT id, name FROM company")
                for cid, cname in cur.fetchall():
                    if cname:
                        key = re.sub(r"\s+", " ", cname.strip()).lower()
                        company_cache.setdefault(key, str(cid))

                def get_or_create_company(display_name: str) -> str:
                    key = re.sub(r"\s+", " ", display_name.strip()).lower()
                    if key in company_cache:
                        db_stats["companies_reused"] += 1
                        return company_cache[key]
                    new_id = str(uuid.uuid4())
                    cur.execute(
                        "INSERT INTO company (id, name, logo) VALUES (%s, %s, NULL)",
                        (new_id, display_name),
                    )
                    company_cache[key] = new_id
                    db_stats["companies_inserted"] += 1
                    return new_id

                for rec in records:
                    cur.execute(
                        """
                        INSERT INTO alumni (
                            url, name, profile_pic, education, year,
                            filter_matched, filter_manual_override,
                            status, scheduled, error, retry_count
                        )
                        VALUES (%s, %s, %s, %s, %s, %s, FALSE, 'FINISHED', NULL, NULL, 0)
                        ON CONFLICT (url) DO UPDATE SET
                            name = EXCLUDED.name,
                            profile_pic = EXCLUDED.profile_pic,
                            education = EXCLUDED.education,
                            year = EXCLUDED.year,
                            filter_matched = EXCLUDED.filter_matched,
                            status = 'FINISHED',
                            scheduled = NULL,
                            error = NULL,
                            updated_at = now()
                        """,
                        (
                            rec.slug,
                            rec.name,
                            rec.profile_pic,
                            rec.education,
                            rec.year,
                            rec.filter_matched,
                        ),
                    )
                    db_stats["alumni_upserted"] += 1

                    # Replace positions & notes for this slug so re-runs stay idempotent.
                    cur.execute("DELETE FROM position WHERE url = %s", (rec.slug,))
                    for role in rec.roles:
                        company_id = get_or_create_company(role.company)
                        cur.execute(
                            """
                            INSERT INTO position (id, url, company_id, position, is_latest)
                            VALUES (%s, %s, %s, %s, %s)
                            """,
                            (str(uuid.uuid4()), rec.slug, company_id, role.position, role.is_latest),
                        )
                        db_stats["positions_inserted"] += 1

                    cur.execute("DELETE FROM notes WHERE url = %s", (rec.slug,))
                    for note_text in rec.notes:
                        cur.execute(
                            "INSERT INTO notes (id, url, note) VALUES (%s, %s, %s)",
                            (str(uuid.uuid4()), rec.slug, note_text),
                        )
                        db_stats["notes_inserted"] += 1
    finally:
        conn.close()

    return db_stats


def main() -> int:
    parser = argparse.ArgumentParser(description="Import psg_cse_alumni.csv into PostgreSQL.")
    parser.add_argument("--csv", default=DEFAULT_CSV_PATH, help="Path to the CSV file.")
    parser.add_argument("--database-url", default=None, help="PostgreSQL connection URL.")
    parser.add_argument(
        "--apply",
        action="store_true",
        help="Write changes to PostgreSQL. Without this flag, runs in dry-run mode.",
    )
    args = parser.parse_args()

    csv_path = Path(args.csv)
    if not csv_path.is_file():
        print(f"CSV file not found: {csv_path}", file=sys.stderr)
        return 1

    records, stats = parse_csv(csv_path)

    print("=== CSV Parse Summary ===")
    print(f"Total CSV rows:                {stats['total_rows']}")
    print(f"Skipped (invalid URL):         {stats['skipped_invalid_url']}")
    print(f"Duplicate slugs (latest kept): {stats['duplicates_overridden']}")
    print(f"Unique alumni records:         {len(records)}")
    print(f"Unique companies (normalized): {stats['unique_companies']}")
    print(f"Multi-role alumni records:     {stats['multi_role_records']}")
    print(f"Total position rows to insert: {stats['total_positions']}")
    print(f"Alumni with no position row:   {stats['skipped_positions_no_company']}")
    print(f"Total notes rows to insert:    {stats['total_notes']}")

    print("\n=== Split Multi-Role Verification ===")
    for rec in records:
        if len(rec.roles) > 1:
            print(f"  @{rec.slug} (row {rec.source_row}):")
            for role in rec.roles:
                flag = " [latest]" if role.is_latest else ""
                print(f"    - {role.company} | {role.position}{flag}")

    if not args.apply:
        print("\nDry-run complete. Re-run with --apply to write to PostgreSQL.")
        return 0

    dsn = resolve_database_url(args.database_url)
    db_stats = apply_records(records, dsn)
    print("\n=== Database Write Summary (Committed) ===")
    for key, val in db_stats.items():
        print(f"{key}: {val}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
