# Web development state — v1.1.0 target
Previous integrated preview: 63fed14. This milestone is a development build, not an accepted production release.

Implemented in this update: shared accessible Select primitive across settings, learning, planner, focus and onboarding; settings groups; screen descriptions; scroll reset; duplicate pull row guard; consistent 1.1.0 metadata; release checklist. Existing Android/Supabase contracts unchanged.

Acceptance pending: npm install and lockfile generation, typecheck, unit tests, production build, browser screenshots and keyboard tests, synthetic Android/web data round trip. No production deployment or live database changes.

Next priorities: finish P0 reliability and design system acceptance in RELEASE_1_1_0.md, then P1 parity and PWA. Sports and new backend contracts remain separate. No release tag yet.

Focus layout refinement: desktop timer and settings use independently sized panels; profile/subject, book/topic and duration inputs are paired, totals are under the timer, and empty dependent selections are disabled. Screenshot acceptance at 1440x900 / 1920x1080 remains pending; smaller screens and expanded session review may scroll naturally.

Pre-publication source review: conflict preservation, recovery owner binding, public-key guard and Cloudflare static security headers implemented; tests and live validation pending. See SECURITY_REVIEW_1_1_0.md. Release remains blocked.
