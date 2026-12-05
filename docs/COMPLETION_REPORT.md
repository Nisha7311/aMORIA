# Completion report, version 0.2.0 (2026-12-05)

Every feature in the specification has code in this release. **None of the new
features has been run on a phone yet**, so none is claimed as proven on devices.

Status: **T** = logic or database rules covered by automated tests ·
**B** = compiles, needs the two-phone test · **C** = also needs configuration.

## Audit of version 0.1 before this release

Working: sign-up, sign-in, couple linking, world rename, shared history, offline
read, backup of those. Placeholders: Money, Quick Add, Plans. Missing: everything
else, plus offline editing. Kept unchanged: migrations 0001 and 0002, accounts,
linking, theme. The phone database is upgraded in place (version 1 → 2).

## Features

| Feature | Code | Status |
|---|---|---|
| Text, emoji, timestamps, history | `ui/ChatScreen.kt`, `data/sync` | T sync / B screen |
| Sent, delivered, read | `domain/Content.kt` (`Chat`) | T / B |
| Reply, react, edit, delete, pin | `ChatScreen.kt`, `0003` ownership rules | T rules / B |
| Search messages, photos, files | `ChatScreen.kt` | B |
| Stickers (emoji set + your own pictures) | `ChatScreen.kt` | B |
| GIF (chosen from the phone) | `ChatScreen.kt`, Coil | B |
| Photo, video, document, camera | `ui/Media.kt`, Storage | T access rules / B |
| Voice record and playback | `ui/Media.kt` | B |
| Audio and video calls | `call/CallManager.kt`, `call_signals` | T signalling rules / B media; C for some networks |
| Love note composer, 5 message types | `ChatScreen.kt` | B |
| Quick messages, custom ones | `ChatScreen.kt` | B |
| Online / last seen | `touch_presence` | B |
| Notifications of all 10 types | `0003` triggers, `notify/` | T creation / B display |
| Instant push when closed | `notify/Background.kt`, `functions/notify` | C: Firebase; untested |
| Notification preferences, deep links, no duplicates | `notify/Notifier.kt` | B |
| Income, expense, categories, shared/individual, notes, receipts | `ui/MoneyScreen.kt` | B |
| Summaries, comparison, 6-month report, CSV | `Money` | T / B |
| Budgets and warnings | `Money`, `TwoVerseApp` | T / B |
| Quick Add (9 actions) | `ui/HomeScreen.kt` | B |
| Calendar, events, location, birthdays, anniversaries | `ui/PlansScreen.kt`, `Plans` | T dates / B |
| Event and task reminders | `Plans.alarms`, `Alarms` | T timing / B |
| Trips with itinerary and checklist | `PlansScreen.kt` | B |
| Tasks, reminders, assignee, priority, history | `PlansScreen.kt` | B |
| Goals, amounts or milestones, progress history | `PlansScreen.kt` | T totals / B |
| Memories | `PlansScreen.kt` | B |
| Home dashboard | `HomeScreen.kt` | B |
| More: rename, name, password, notifications, privacy, backup, sign out | `ui/MoreScreen.kt` | B |
| Offline changes, retry, duplicate prevention, conflicts | `SyncEngine.kt`, `push_items` | T |
| Backup and restore of all modules and files | `domain/Archive.kt`, `restore_items` | T format and database / B |
| Privacy: row-level security, private files | migrations | T on local PostgreSQL |

## Differences from the reference image

- No cartoon avatars, couple sticker artwork or castle wallpaper: that artwork has
  to be drawn or licensed. Stickers are emoji, or pictures you add.
- GIF search is not included; GIF services need an external API.

## External dependencies

| Needed for | What | Without it |
|---|---|---|
| Everything new | Run migration `0003` | The app shows "offline" and keeps changes on the phone |
| Instant notifications, ringing when closed | Firebase project + `notify` function | News about every 15 minutes; a call rings only if the app is open |
| Calls on restrictive networks | A TURN server | Some calls fail to connect |

## Known limits

- Two edits to the same field: the one that reaches the server last wins. Previous
  values are kept in `item_history`.
- A call needs the app to stay on screen.
- Files are limited to 25 MB; the free plan reportedly offers 1 GB in total.
- Local reminders may arrive a few minutes late, and force-stopping the app stops
  all notifications.
- Deleted records are hidden, not erased, and there is no in-app screen to undo.
- Debug build; not signed for release.

Modules from the very first brief that this specification does not list (shopping,
health, virtual pet, virtual home, rewards, loans/EMI/deposits) are not included.
