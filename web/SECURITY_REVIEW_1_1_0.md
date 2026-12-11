# Web v1.1.0 — pre-publication security review

Scope: static source review of 470a71c and its Supabase migrations, not a penetration test or hosted database verification.

## Findings
- Release blocker: web/package-lock.json absent from Git. Generate from approved dependency resolution, review npm audit and commit only the lockfile (never .env.local). Use npm ci thereafter. No dependency audit has run in this environment.
- Data integrity: conflicting writes removed local mutation even if server retained another version. Changed: preserve conflict, allow local JSON export and explicit discard. Do not blindly replay a conflict against a new base version.
- Static hosting: missing response headers. Added Cloudflare Pages _headers for anti-framing, nosniff, referrer privacy, permissions and indexing. CSP remains a blocker: validate a policy against Next static inline bootstrap and animation styles; do not ship unsafe-eval or an untested restrictive policy. Verify headers actually appear on deployed responses. noindex is not access control.
- Auth: recovery authorization previously boolean and not tied to current owner; now bound to exchanged session owner and cleared on account change. Recovery purpose and email delivery still require end-to-end tests. Account setup/settings now recheck user before RPC. These checks do not replace server authorization.
- Client config: public key runtime guard rejects obvious secret keys and non-anon legacy JWTs. Build-time check and secret scan are still mandatory; NEXT_PUBLIC variables are embedded even if rejected at runtime.
- Browser persistence: Supabase tokens and pending records are JS-accessible; XSS and shared browser profiles remain risks. Pending data retained on logout intentionally; no encrypted local vault or complete offline DB. No sensitive health records until consent and data design.
- SQL source: owner filters, RLS and restricted writer roles present. Hosted permissions, anonymous access, cross-tenant read/write and stale/duplicate requests not verified in this review.

## Release gates
1. Lockfile, npm ci, npm audit, typecheck, tests, static production build and secret scan.
2. Two synthetic accounts: auth, recovery, owner isolation, RPC bypass, concurrent edits, retry, deletion/tombstones, Android/web round trip.
3. Preview deployment: CSP and headers, auth redirects, preserve Android app link and assetlinks, mobile/desktop browser acceptance. No real account deletion tests.
4. Explicit deployment approval after findings are resolved. No production publish or release tag from this review.

## Sports
Separate opt-in module following Android master roadmap. Workout templates, exercise types, sets/reps/load/time, history and PRs first. Body measurements and health/photographs require explicit per-type cloud consent, data minimization, account isolation and deletion/export. No health-data schema or live migrations added here.

## Build and dependency policy follow-up
- Production-mode static builds validate public client configuration in next.config.ts before bundling. Synthetic fixtures and negative tests cover missing or privileged keys and malformed origins. Hosted authentication remains a separate gate.
- GitHub dependency review uses the existing reviewed Android SPDX allowlist instead of the invalid Proprietary identifier. Existing web lockfile licenses require their own distribution/notice review (including fonts, native build tooling and data licenses); no blanket exception is granted. The dependency diff check is not a full license audit.
- The web workflow also runs when the shared security verification script changes. Browser and deployment acceptance remain separate; no publication is authorized by this change.
