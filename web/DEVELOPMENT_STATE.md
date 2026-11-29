# Web development state

Current milestone: integrated workspace preview, not production 1.0.

Implemented: authentication and onboarding, read-only dashboard, local focus timer with terminal RPC, subject/book/topic editing, planner day/week/month/agenda, period analytics, account/goal/skill/theme settings, owner-scoped mutation retry queue.

Acceptance pending: typecheck, tests, static build, screenshot review, synthetic two-account RPC tests, Android cross-device round trip, session recovery and conflict tests. No live deployment or migrations were run.

Next: persist a complete IndexedDB snapshot and transactional outbox; automated retry/backoff and multi-tab ownership; PWA/service worker with safe auth routing; full timer engine parity; recurring task series, external calendars and reminders; advanced learning, sports data contract, export/import and accessibility. Preserve Android auth path and assetlinks. Never deploy over existing production auth files without checking them. Sports and health data require separate explicit consent and storage rules.
