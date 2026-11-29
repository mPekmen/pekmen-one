# Pekmen ONE Web

Initial read-only Next.js static export. Use the existing Supabase public client configuration in `.env.local` (copy `.env.example`). Never use a service-role key. No database migrations or writes to personal records. Password sign-in only; the Android deep-link route is not replaced by this prototype.

Run `npm install`, `npm run typecheck`, `npm run build`, `npm run dev` from `web/`. Static output: `out/`. Do not deploy over the existing authentication site until its deep-link and assetlinks routes are preserved. Verify with synthetic accounts before production. The initial dashboard reads only synchronized terminal sessions and subjects through the versioned pull RPC; no active timer control, offline cache or PWA yet. Lockfile must be generated and committed after dependency resolution and verification.

## Web authentication

Email/password signup and password recovery use Supabase Auth PKCE. Add exact redirect URLs `http://localhost:3000/?auth=confirm` and `http://localhost:3000/?auth=recovery` to the development project's redirect allowlist. For production use the corresponding HTTPS web origin, retaining existing Android redirects. Confirm email delivery and templates use the confirmation URL and preserve the redirect target. PKCE links must be opened in the same browser where the request originated. Web signup creates an Auth account only; Android onboarding / recovery profile setup is still separate. Test with synthetic accounts before enabling production signup. Do not change the existing mobile redirect or site URL just to enable web auth.

## Standalone web milestone

Web now checks the same v1/v2/v2 capabilities as Android before allowing setup. Account recovery is read by owner; only a successful absence starts onboarding. Initial setup uses revision zero and never overwrites an existing account. New subjects are created through the versioned push RPC; uncertain writes retain the same mutation ID while the form remains mounted. This is online-only, not a durable outbox. No live focus/session writing, planner editing, full offline support, or production deployment yet. Production redirects are https://one.pekmen.net/?auth=confirm and https://one.pekmen.net/?auth=recovery; retain Android app-link paths and assetlinks when deploying. Local redirects remain separate for PKCE. Verify with synthetic accounts before production.

## Focus milestone

Browser-local timer supports stopwatch, custom countdown, and manual-transition Pomodoro (short break configurable, long break 15 minutes every four completed focus cycles). The owner-scoped localStorage record retains segments and a stable mutation ID across reloads. Completing and explicitly saving pushes a terminal session through the existing RPC; uncertain writes are kept locally for retry. Single-tab use only: storage event detection is not a distributed lock. No background alarms, cross-device live timer, durable general outbox, or offline authentication yet. Browser timestamps are wall-clock based and subject to clock changes. Verify on a synthetic account, including Android import, pause, reload, and replay before production use.

## Integrated workspace milestone
Learning CRUD (non-destructive archive for subjects), book progress and topics; planner day/week/month/agenda and non-recurring task completion; period analytics; recovery revision-checked account/goal and skill selection; focus links and optional review. New learning and planner mutations persist in owner-scoped browser storage with explicit retry. This is not a full offline database, cross-tab lock or autonomous sync engine. Existing recurring tasks are displayed without implementing series completion. No external calendar writes, sports schema, native widget parity or service worker. Verify all writes with synthetic users and the Android client before production. No migration or deployment in this commit.

Run `npm test` with a recent Node 22+ runtime for domain helper tests. Theme and day rollover use existing recovery preferences. All tests still require execution; no production deployment.

## v1.1.0 development target
See [RELEASE_1_1_0.md](RELEASE_1_1_0.md) for the complete design, reliability, feature and release checklist. Install dependencies before building; the shared Select uses Radix. Version 1.1.0 is a development target until acceptance passes. No production release or tag yet.
