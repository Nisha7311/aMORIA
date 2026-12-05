# Testing

## Automated results, version 0.2.0, 2026-12-05

| Suite | Tests | Result |
|---|---|---|
| `AppViewModelTest` (session, offline, retention, backup) | 15 | pass |
| `SyncEngineTest` (offline queue, merge, retry, quota, file safety; fake server) | 8 | pass |
| `ContentTest` (money, dates, alarms, goals, receipts, archive) | 9 | pass |
| `RulesTest`, `PortabilityTest` | 5 | pass |
| `CoupleLinkingDbTest` (real PostgreSQL 16) | 16 | pass |
| `SharedContentDbTest` (sync, permissions, notices, signals, files, restore) | 10 | pass |
| **Total** | **63** | **pass** |

`assembleDebug` succeeds; `lintDebug` reports 0 errors, 33 warnings.

Supabase is stubbed in the database tests, including Storage. The Edge Function,
Realtime, FCM, WebRTC, the Room upgrade on a device and all screens have **no**
automated tests.

## Owner-reported on phones

Version 0.1: both accounts created and linked. Nothing in 0.2 has been run yet.

## Two-phone checklist (A and B)

| # | Test | Expected | Result |
|---|---|---|---|
| 1 | Install 0.2 over 0.1 on both | Still signed in and linked | |
| 2 | A sends text, emoji, sticker | B receives; ticks reach "Read" | |
| 3 | GIF, photo, camera, video, document | Open on B | |
| 4 | Voice message | Plays on B | |
| 5 | Reply, react, edit, delete, pin, search | Same on both | |
| 6 | Love note and quick messages, custom one | Arrive with type shown | |
| 7 | Audio call, then video call; decline once | Both hear and see | |
| 8 | Call on mobile data | Connects, or says a relay is needed | |
| 9 | Expense, income, edit, delete, category, budget, CSV | Synced; warning when over | |
| 10 | Event with reminder, birthday, trip checklist | Synced; reminder rings | |
| 11 | Task assigned to B, complete it | B notified; history shows it | |
| 12 | Goal with amount and with milestones | Progress matches | |
| 13 | Memory with photo; edit; search | Synced | |
| 14 | Each Quick Add button | Saves | |
| 15 | Airplane mode: add records and a photo, restart, reconnect | All arrive once | |
| 16 | Both edit one task while A is offline | Different fields both kept | |
| 17 | App closed: send a message | Alert within ~15 min (instantly with Firebase) | |
| 18 | Tap each kind of notification | Opens the right screen | |
| 19 | Turn a notification type off | No alert | |
| 20 | Backup, then restore twice | No duplicates; files included | |
| 21 | Third account | Sees nothing of yours | |
| 22 | Change name, password, privacy switches | Behave as labelled | |
