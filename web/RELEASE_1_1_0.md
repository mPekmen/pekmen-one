# Pekmen ONE Web v1.1.0 — Release plan & acceptance
Status: development target, not a published release. Existing violet visual identity, Next.js static export and Supabase contracts remain. Do not touch live Android branch or migrations in this release without separate review.

## P0 — Design system and interaction quality
- Shared design tokens: Midnight Violet / Daylight Violet, semantic text, borders, states, spacing 4/8/12/16/24/32, readable desktop/mobile type, tabular timer numbers. No hard-coded third-party blue selection.
- Shared controls: accessible Select, Button, Input, Textarea, Checkbox, SegmentedControl, Dialog, Tooltip, Date/time, Toast, Empty, Skeleton, Error, confirmation, disabled/loading states. Every action has a clear label and feedback. Avoid fake controls.
- Select acceptance: keyboard arrows, typeahead, Enter/Escape, selected indicator, outside click, viewport collision, scrollable long list, focus return, empty choice, disabled choice, form submission, mobile touch, both themes.
- Forms: group settings, label units, required/optional hints, field errors, prevent duplicate submit, dirty-state navigation warning, save only acknowledged changes. Settings retain unrelated cloud preferences and revision.
- Layout: sticky header must not obscure content, navigation resets appropriate scroll, sidebar collapse and persistence, consistent card widths and 44px touch targets, no horizontal overflow except intentional calendar scrolling.
- Animation: 150–250ms UI transitions, limited transforms/opacity, reduced-motion honored, no continuous decorative animation. Animate meaningful state changes and avoid layout shift. Real screenshots at 1440x900, 1920x1080, 768px and 390px.
- No development indicator in user-facing workspace. Version sourced consistently; no production-ready label before acceptance.

## P0 — Data and reliability
- Review authentication PKCE confirmation/recovery, account switching, owner-checked reads/writes, recovery revision CAS, tombstones, repeated requests and stale writes. Never use service role in client.
- Owner-scoped IndexedDB cache + durable outbox; persist before network; retry with same mutation id; server acknowledgement and conflict comparison; backoff, online/focus events, manual retry, cross-tab locks, logout with pending data warning. Do not silently erase local records.
- Timer: test pause/resume, phase expiry, page reload, clock changes, navigation, multiple tabs, browser sleep, zero duration, bounded segments, timezone/rollover and optional reflection. Local active session only, terminal RPC. Do not promise background alarms.
- Verify Android/web round trip on two synthetic accounts; RLS negative tests; no testing with real user deletions.
- Dependency lockfile, typecheck, domain tests, production build, browser tests, accessibility and security checks.

## P1 — Complete workspace
- Dashboard: daily and weekly targets, actual totals, recent sessions, upcoming tasks, meaningful zero states and direct quick actions.
- Focus: shared profile defaults, custom profiles and archive, duration presets, task/book/topic links, rating and note, historical entries, phase controls and keyboard shortcuts. No grayscale or wallpaper effects.
- Learning: subject/library/topic hierarchy, page/chapter progress, archive/restore, skill selection, daily/weekly targets and drilldown; prevent invalid relationships and preserve historical statistics.
- Planner: day/week/month/agenda, consistent date navigation, task CRUD, priorities, recurrence series semantics, calendar connection/consent, notifications and drag/drop plus keyboard alternative. Backend extensions need staged migration review.
- Analytics: day/week/month/custom filters, real focus and break totals, goal completion, subject/skill breakdown and export. Handle zero and empty data, archived subjects, rollover, DST and duplicates.
- Account/settings: profile, goals, weekday goals, theme, language, focus options, sync status/errors, privacy/export and account security. Sensitive deletion separate explicit confirmation and server-side authorization.
- PWA: manifest/icons, HTTPS, safe app shell cache, no cached auth/API responses, offline state and update handling. Test Windows installation and recovery. Do not claim full offline until validated.

## P2 — Separate contracts, deployment
- Sports and Health: only after Android-compatible schema, permissions, consent and owner isolation; not fake local-only screens passed off as cloud parity.
- one.pekmen.net: retain existing Android /auth/pekmen-one and /.well-known/assetlinks.json. Production confirm/recovery URLs on same origin; keep localhost redirects for development. Verify email templates/SMTP, CSP/security headers, rollback and deployment preview before switching production.
- CI: pinned dependency lock, test/typecheck/build plus browser tests with synthetic data; artifact and release checks. No release tag until all scoped P0 tests pass.

## Release evidence
Implemented in initial 1.1.0 change: reusable Radix Select across workspace/setup, grouped settings, per-screen subtitles, scroll reset, dropdown/controls styling, duplicate pull row guard, simplified goal indicator, disabled development indicator, version and plan. Other checklist items are targets, not implemented claims. Build, browser and real cloud tests pending. Do not release or deploy until scope and acceptance are verified.
