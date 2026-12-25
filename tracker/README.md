# TheTask tracker (go.thetask.tech)

Self-hosted copy of formtraceker (6 Dec 2026): same forms, short links, `?tg=` Telegram ID, leads, postback and Excel export,
but the data lives in our own PostgreSQL on the Hostinger VPS (no Supabase).

- Short link: `https://go.thetask.tech/<ending>` (old style `/r/<ending>` also works).
- Image: `ghcr.io/xerocodeindia-creator/telegramlive:tracker-latest` (built by `.github/workflows/tracker-image.yml`).
- VPS Docker project `thetask-tracker`: `app` + `db` (postgres:16) + `backup` (nightly pg_dump, 14 days).
- Env (VPS project .env only, never committed): DATABASE_URL, POSTGRES_PASSWORD, ADMIN_PASSWORD, SESSION_SECRET, POSTBACK_SECRET, NEXT_PUBLIC_APP_URL.
- Schema: `db/schema.sql`, applied at every start by `db/migrate.mjs`.
- One-time import from the old tracker: `POST /api/admin/import {url, password, dryRun}` (admin only).
- The old formtraceker on Vercel keeps running unchanged.
- Claude connector (26 Dec 2026): `https://go.thetask.tech/mcp` (`app/mcp`, `lib/mcp-tools.ts`), sign-in with the tracker password (`app/oauth`, `lib/mcp-auth.ts`). Changes need a preview and its confirm_code; there is no delete. Connected accounts: Settings tab.
- Leads page: newest 100 rows, 100 more per press, refresh every 30 s; Excel still has all rows.
