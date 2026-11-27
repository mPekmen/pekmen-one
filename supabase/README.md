# Pekmen One — Supabase Backend & Strict RLS Setup

Pekmen One keeps personal data in account-scoped local storage. Cloud networking is enabled by default. Building with `pekmen.cloudEnabled=false` removes `android.permission.INTERNET`. The optional sync and Private Circles features also have a separate `CloudRlsGateProvider` gate:

1. `compiledWithCloudFlag == true` (cloud flavor/property enabled in Gradle)
2. `backendEndpointConfigured == true` (supply `pekmen.supabaseUrl` and `pekmen.supabasePublishableKey` locally)
3. `rlsVerified == true` (verified live migration & cross-tenant RLS test suite pass)

## Migration Overview

`supabase/migrations/20261119000001_m4_m5_m6_schema_and_rls.sql` provisions:

- **Personal M4/M5 tables**: `focus_profiles`, `learning_subjects`, `learning_books`, `learning_topics`, `focus_sessions`, `focus_session_segments`, `planner_tasks`
- **Idempotency ledger**: `sync_mutation_ledger` + `public.claim_sync_mutation(...)` deduplicating retries on `mutation_id`
- **Conflict comparator**: `public.should_incoming_mutation_win(...)` enforcing tombstone-first, then `client_updated_at_ms`, then `version`
- **Private Circles (M6)**: `social_circles`, `social_circle_memberships`, `social_member_summaries` + `public.join_circle_by_invite_code(...)`

The V2.2 migrations run in filename order, from `20261127000001` through `20261127000005`. They add the recovery manifest, restrict the circle membership RPC, add delta reads and tombstone protection, enable batched writes through a dedicated non-login role subject to RLS, and add an allowlist of portable focus preferences. Migration `20261127000004` needs a migration identity that can create and assign the dedicated role. Verify this on a disposable instance before deployment.

Enable the Android sync path with `-Ppekmen.syncEnabled=true` after the matching migrations and two-account tests pass in the target test environment. Configure the Supabase origin and publishable key locally.

## Security & RLS Invariants

- Every table executes `ENABLE ROW LEVEL SECURITY` and `FORCE ROW LEVEL SECURITY`.
- Personal data policies compare the row owner against `auth.uid()`. Circle policies also check membership and sharing consent.
- `BEFORE INSERT OR UPDATE` triggers overwrite `owner_user_id := auth.uid()` and reject any attempt to mutate `owner_user_id` or resurrect a soft-delete tombstone (`deleted_at_ms`).
- `social_member_summaries` has **zero columns** for raw sessions, reflection notes, ratings, books, topics, or planner tasks, and its `SELECT` policy allows reads **only** by active circle members when the target member has `share_enabled = TRUE` and `left_at_ms IS NULL`.
- Membership triggers automatically purge a user's `social_member_summaries` whenever `share_enabled` flips to `FALSE` or `left_at_ms` is set.

## Applying & Verifying Locally

```bash
supabase start
supabase db push --local
```

Run each SQL file in `supabase/tests` with `psql -X -v ON_ERROR_STOP=1` against a disposable local database after applying the migrations. The tests use synthetic identities and roll back their fixtures.

Verify RLS with two separate authenticated test JWTs (`User A` and `User B`):
1. Confirm `User B` cannot `SELECT`, `INSERT`, `UPDATE`, or `DELETE` any row owned by `User A`.
2. Confirm `pekmen_sync_push_v1` returns `deduplicated = false` on the first mutation and `true` for that owner's retry.
3. Confirm non-members and opted-out members (`share_enabled = FALSE`) are invisible in `social_member_summaries`.
4. Never embed any Supabase service-role secret in any Android build or mobile code; mobile clients use only the public `anon` key paired with user-scoped JWTs.
