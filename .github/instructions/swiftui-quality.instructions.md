---
description: Rotam SwiftUI performance, interaction and account presentation rules
applyTo: 'ios/Rotam/App/**,ios/Rotam/Core/**'
---

Never decode all plan JSON, parse metadata, or sort the full dataset from a
SwiftUI body/computed view property. Build PlanPresentation off the main actor
when records change, and refresh clock-dependent lists separately. Cache UIFont
construction too. Unchanged server snapshots must not rewrite disk or publish
the full records again; cloud decoding and validation run off the main actor.

The complete visible button label, including padding and Spacer, must be inside
the hit region. Use the shared styles and move sidebar padding/background into
the label. Test a point in the blank padding, not only the text or AX center.
Fill destination backgrounds across the window, including full-screen margins.

The approved AI voices are Kore, Puck and Aoede only. Do not reintroduce system
speech or an automatic system-voice fallback; show an actionable service error.
Use the Google/Firebase photo URL for the account avatar, with initials only
when the image cannot be loaded.

Once consented and account-bound, sync is automatic: listener, local-change
signal, network recovery and foreground catch-up. Never cancel an in-flight
sync just to debounce another signal. Reject old-session callbacks, preserve
real conflicts for review, and retry temporary failures with bounded backoff.

## Learnings

Transient notices expire after three seconds using a deadline independent of the
animation's completion; the circular indicator is decoration, not the timer.
Give each notice a fresh identity even when its text repeats, and replace stale
notices rather than queueing them. Expiring or replacing a panel must never
cancel an undo operation the user already requested. Keep shared feedback around
80–120 ms and navigation around 170–180 ms, preserving reduced-motion behavior.

Review welcome cards must respond to normal launch and each foreground visit,
not only notification links. Closing them lasts only for that foreground visit.
Known ends take precedence; start-only plans become reviewable after their start,
and untimed plans after their day. Asking never assigns an outcome automatically.
Present the native welcome after the scene has had time to finish its first layout.

AI-generated categories are unrestricted one-word Turkish strings. Keep legacy
labels readable without coercing new categories into an enum during sync/backup.
Use a small cancellable title-only request, debounce, account-scoped cache, and
immediate local feedback; never block saving on classification. Preserve consent.

Keep category imagery separate from the single outcome control: completed has
one brand-colored check, not-done has an explicit minus and label, partial has a half
circle. Normal status, edit, create, postpone and goal-progress actions must not
show undo/toast panels; reserve recovery panels for deletion or hard-to-rebuild
batch actions, and do not overwrite a live deletion receipt with a silent edit.

Review decks freeze the displayed record and count while a write resolves. On
success animate that same card out, reset drag/opacity without animation, then
reveal the next record; failed writes keep a usable current card. Never reset a
released drag to the center before recording its action or reuse its offset for
the next card. Gesture and visible-button actions must follow the same flow.

GoalPresentation, like PlanPresentation, is built off the UI actor. Goal list/detail
views consume its cached steps, totals and logs instead of reparsing the full ledger
when the window resizes. Keep quantity entry and plan completion separate.
