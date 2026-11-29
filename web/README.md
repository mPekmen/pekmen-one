# Pekmen ONE Web

Initial read-only Next.js static export. Use the existing Supabase public client configuration in `.env.local` (copy `.env.example`). Never use a service-role key. No database migrations or writes to personal records. Password sign-in only; the Android deep-link route is not replaced by this prototype.

Run `npm install`, `npm run typecheck`, `npm run build`, `npm run dev` from `web/`. Static output: `out/`. Do not deploy over the existing authentication site until its deep-link and assetlinks routes are preserved. Verify with synthetic accounts before production. The initial dashboard reads only synchronized terminal sessions and subjects through the versioned pull RPC; no active timer control, offline cache or PWA yet. Lockfile must be generated and committed after dependency resolution and verification.
