---
description: Portable goal ledger, grouped routine slots and safe device verification
applyTo: 'app/src/**,ios/Rotam/**,ios/RotamTests/**,app/build.gradle'
---

Goals with a tracking mode use schema 5. Preserve legacy counters and period anchors;
never derive pages/minutes from a title or silently reinterpret an existing unit.
Steps (GOAL_STEP) and contributions (GOAL_LOG) have stable portable IDs. Compute
progress from live contributions, preserve over-target totals, and rebuild the
linked plan projection in the same transaction. A direct contribution cannot
complete an unrelated plan. Reversal keeps its historical record.

Independent offline contributions merge additively. Plan outcome/amount fields
are derived from the merged ledger; do not treat those fields alone as conflicting
edits. Real schedule, note, contribution correction and archive conflicts still
require review. Session IDs include both goal and occurrence UID. Sync observers,
backup codecs and validators must include the goal-record table. Old clients must
reject schema 5 instead of decoding and re-uploading a lossy dataset.

A multi-time routine is one series and one plan per day. Store routineTimes and
per-occurrence routineChecks in metadata; fresh occurrences must clear checks.
Each slot has its own alarm/action. Checking or dismissing one slot must not mute
the remaining slots. Explicit plan times are not shifted by legacy quiet settings
or suppressed by a global automatic-notification budget.

Follow-up AI messages need the actual unsaved draft fields, not only the assistant
announcement. Never send draft IDs as stored plan IDs. Distinguish a deadline day
from a scheduled day. Clear weekday/deadline/repeat corrections can be handled
locally while preserving the draft and requiring approval before saving.

Run destructive UI fixtures only in the isolated `rotamUiTest` app identity
(Gradle argument `-P'rotamUiTest'`, package com.rota.app.uitest).
This build intentionally omits Firebase provisioning and cannot access personal
app data. Never clear or uninstall com.rota.app for verification. Espresso 3.7+
is needed on recent Samsung/Android releases: older versions reflect on the removed
InputManager.getInstance method. Lazy-list tests should scroll the parent to a
node; offscreen children may be disposed during keyboard/layout transitions.

Schema 5 adds optional parentUid/dependencies/criteria and goalLinks. Keep each quantity tied to its explicit unit. A mixed goal roadmap step never increments its page or money total. Source-backed contributions are derived and edited through their original source, not as independent measurements. AI goal approval is atomic and idempotent; only selected routines and near-term steps enter the calendar.
