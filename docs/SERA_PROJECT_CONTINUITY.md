# Sera Project Continuity — 1.0.168 candidate

Base: published stable integration 1.0.167 (cbfae7ae4bd0a4f4a4da4f310365f81e045a3d33). Preserves official logo and Messages wrapper contrast; supersedes the obsolete 1.0.166 candidate.
This isolated Android change does not modify the web, camera, live streaming, or media engine.

## Source findings and changes
- MainActivity previously keyed the inbox overlay by account AND incoming thread route. A notification or call route to the same active conversation could destroy the composition and recreate message, identity, and list state. The new account-owned SeraInboxContinuity retains one active conversation, its scroll state, and inbox data; different explicit routes reset the thread, and explicit thread exit clears selection. Effects/playback remain composition-scoped.
- Presence and typing polling used active-call and full network-link snapshots as effect keys. Call toggles restarted these loops. The new keys track availability and stable conversation identity; updated scheduling policy is read without restarting the loop.
- Active participant identity reuses a signed image only for the same authorized peer/path within a bounded window. Missing/changed avatar paths do not reuse the old photo.
- Pending-send restoration never clears composer state based on matching text. Text outbox read errors retain in-memory entries. Profile data is account-scoped, retained across destination changes and token renewal; profile edits reconcile without clearing existing details first. Profile refresh does not show a full loading card if identity already exists.

## Verification gate
New policy tests cover same/different routes, retained state identity and eviction, and bounded avatar reuse. Required before public release: compile both native variants, run native visual/messaging/localization checks, signed call smoke, and real-device call/cancel/return, picker/permission return, profile/back, offline/reconnect, draft/scroll, sign-out and account-switch tests. Check request counts and screenshots before/after. No runtime or release success is claimed by this source change.

Remaining scope: process-death restoration beyond existing encrypted storage, fully retained feed/search/profile data across every destination, measured device performance, and granular instrumentation of actual call-return behavior. Do not merge or publish until the required checks pass.
