# Pekmen One — Supabase Backend & Strict RLS Setup

Pekmen One keeps personal data in account-scoped local storage. Cloud networking is enabled by default. Building with `pekmen.cloudEnabled=false` removes `android.permission.INTERNET`. Personal sync also requires `pekmen.syncEnabled=true`, a configured Supabase endpoint, and a compatible server protocol. PostgreSQL grants, RLS, and RPC ownership checks enforce authorization. Private Circles' separate legacy `CloudRlsGateProvider` remains disabled in the app.

## Migration Overview

`supabase/migrations/20261119000001_m4_m5_m6_schema_and_rls.sql` provisions:

- **Personal M4/M5 tables**: `focus_profiles`, `learning_subjects`, `learning_books`, `learning_topics`, `focus_sessions`, `focus_session_segments`, `planner_tasks`
- **Idempotency ledger**: `sync_mutation_ledger` + `public.claim_sync_mutation(...)` deduplicating retries on `mutation_id`
- **Conflict comparator**: `public.should_incoming_mutation_win(...)` enforcing tombstone-first, then `client_updated_at_ms`, then `version`
- **Private Circles (M6)**: `social_circles`, `social_circle_memberships`, `social_member_summaries` + `public.join_circle_by_invite_code(...)`

Apply the baseline migration `20261119000001`, then V2.2 migrations `20261127000001` through `20261127000007` in filename order, followed by `20261129000001` and `20261129000002`. Migration 06 restricts recovery writes to the versioned RPC and bounds batch payloads. Migration 07 adds weekday goals and owned skill topic IDs. Migration `20261129000001` removes legacy API-role table privileges on sync data and grants authenticated reads subject to RLS. Migrations 04 and 06 require a migration identity that can create and assign the dedicated non-login roles.

Migration [20261129000002](migrations/20261129000002_v22_hosted_writer_identity.sql) fixes hosted writer access to the current request identity. It keeps `pekmen_private` outside the Data API schema allowlist and routes the writer RPCs, their triggers, and the applicable RLS policies through an invoker helper that reads the verified request claims. Hosted writers keep their limited roles and can operate without `USAGE` on `auth`. After applying this migration with the application migration identity, run the [read-only verification queries](verify/hosted_writer_identity.sql), then repeat the two-account recovery and sync acceptance checks on an approved synthetic test target. The capabilities RPC can succeed before the writer repair. [Supabase hosted Auth schema guidance](https://supabase.com/kb/troubleshooting/permission-errors-when-granting-custom-roles-access-to-the-auth-schema-9e32e7)

The writer paths include the recovery v2 RPC and its internal v1 implementation, the push RPC and its internal batch, and the owner, segment, ledger, and sync identity triggers. The recovery skill-preferences trigger reads topics through the updated owner policy. Pull and capabilities run as the authenticated API role, which retains its supported access to `auth.uid()`. Circle calls use their own policies and execution roles.

Enable the Android sync path with `-Ppekmen.syncEnabled=true` after the matching migrations and two-account tests pass in the target test environment. Configure the Supabase origin and publishable key locally.

For staging, use a separate project origin, Android App Links host and synthetic sign-in accounts. Set Gradle properties outside the repository for that build. The authenticated capability RPC checks the schema contract. Record the PostgreSQL/RLS and PostgREST results separately. Configure ingress request limits before JSON parsing. The SQL RPCs enforce an 8 KiB recovery payload, a 1 MiB sync request, 128 KiB per mutation and 20 mutations per batch.

After migration and the SQL fixtures, run `scripts/test-staging-recovery.ps1 -StagingUrl <approved-staging-origin> -ExpectedStagingHost <approved-staging-host>` in PowerShell 7. Supply the publishable key and two unused synthetic user tokens through `PEKMEN_STAGING_PUBLISHABLE_KEY`, `PEKMEN_STAGING_FIXTURE_A_ACCESS` and `PEKMEN_STAGING_FIXTURE_B_ACCESS`. The HTTP fixture creates a recovery row for synthetic account A.

On a disposable emulator, sign in as A, set a weekday goal and skill topic, complete a linked focus session offline, reconnect and sync. On a second clean emulator, sign in as A and verify recovery, history and preferences. Sign in as B and verify A's data remains inaccessible. Edit the same revision on both A devices and confirm the server rejects the stale revision. Repeat with a deletion to confirm the tombstone prevents a stale update from resurrecting the record.

For the device acceptance check, use synthetic account content and test both widget sizes in Turkish and English with light and dark themes. Check idle, running, paused, waiting for the next phase, signed-out and locked states. Use a long topic and calendar title, and check 100% and enlarged font sizes. Confirm that the primary control remains visible, a stale widget action cannot finish a new timer, and switching accounts hides the previous account’s data. Record launcher visual results separately from automated state tests.

## Security & RLS Invariants

- Every table executes `ENABLE ROW LEVEL SECURITY` and `FORCE ROW LEVEL SECURITY`.
- Personal data policies compare the row owner against the current verified request identity. Circle policies also check membership and sharing consent.
- `BEFORE INSERT OR UPDATE` triggers bind `owner_user_id` to the request identity and reject attempts to change the owner or resurrect a soft-delete tombstone (`deleted_at_ms`).
- `social_member_summaries` has **zero columns** for raw sessions, reflection notes, ratings, books, topics, or planner tasks, and its `SELECT` policy allows reads **only** by active circle members when the target member has `share_enabled = TRUE` and `left_at_ms IS NULL`.
- Membership triggers automatically purge a user's `social_member_summaries` whenever `share_enabled` flips to `FALSE` or `left_at_ms` is set.

## Applying & Verifying Locally

```bash
supabase start
supabase db push --local
```

Run each SQL file in `supabase/tests` with `psql -X -v ON_ERROR_STOP=1` against a disposable local database after applying the migrations. The tests use synthetic identities and roll back their fixtures.

For the concurrent recovery regression, run `tests/concurrency/seed_recovery.sql` on a fresh disposable test database, run `pgbench -n -c 2 -j 2 -t 1 -f tests/concurrency/recovery.pgbench` against the same database, and finish with `tests/concurrency/verify_recovery.sql`.

Verify RLS with two separate authenticated test JWTs (`User A` and `User B`):
1. Confirm `User B` cannot `SELECT`, `INSERT`, `UPDATE`, or `DELETE` any row owned by `User A`.
2. Confirm `pekmen_sync_push_v1` returns `deduplicated = false` on the first mutation and `true` for that owner's retry.
3. Confirm non-members and opted-out members (`share_enabled = FALSE`) are invisible in `social_member_summaries`.
4. Never embed any Supabase service-role secret in any Android build or mobile code; mobile clients use only the public `anon` key paired with user-scoped JWTs.
