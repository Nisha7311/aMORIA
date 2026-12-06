# Smart Reminders (version 0.9.0)

Repeating reminders through the day: Drink Water every 30 minutes from 8 AM to 10 PM,
Take a Break every hour, Lunch at 1 PM... Open **More → Smart Reminders**.

## Status: written, NOT yet built or run
The development PC had no JDK or Android SDK when this was written, so **nothing here has
been compiled, unit-tested or run on a phone.** Do these first, in order:
1. `./gradlew testDebugUnitTest` — `RoutinesTest` (26 tests) checks the schedule maths, quiet
   hours, snooze/skip/pause, missed-ring recovery, time zones, messages and sharing.
2. `./gradlew assembleDebug` — fix any compile error in the new files (listed below).
3. Run the phone checklist at the end of this page.
4. For shared reminders only: Supabase SQL Editor → run `supabase/migrations/0009_routines.sql`.
   Until then shared reminders stay queued on the phone (the app already tolerates this).

## How it rings (no dependence on the app being open)
- One **exact alarm per reminder** (`AlarmManager.setExactAndAllowWhileIdle`), always set for
  that reminder's *next* ring only. When it fires, the notification is shown and the next
  alarm is set. Edits, deletes, switch-off, pause and quiet hours all recompute it, and the
  previous alarm is replaced or cancelled, so none go stale.
- Rebuilt after: phone restart, app update, clock change, time-zone change, app start, and by
  a half-hourly `WorkManager` safety check. If rings were lost (phone off), you get **one**
  quiet note per reminder ("You missed 3 'Drink Water' reminders"), never a burst. Only the
  last 3 hours are reported, never anything from before the reminder existed.
- A ring is shown at most once (the key `routine:<id>:<time>`), even if Android delivers an
  alarm twice.
- Times follow the phone's current clock and zone: 8 AM stays 8 AM after travelling.
- Android 12+: exact-alarm permission is declared (`USE_EXACT_ALARM`). If it is ever off, or
  battery saving is on, the screen shows a fix button. Without exact alarms Android may delay
  rings by minutes. Force-stopping the app cancels all alarms until it is opened again.

## Using it
- **Create**: name, icon, optional note and own message, message style (Funny, Cute, Romantic,
  Savage, Caring, Motivational), repeat interval (5 min to 8 h, once a day, or custom 5+ minutes),
  Start, End, optional First notification, days (every day, weekdays, weekends, chosen days,
  custom dates), and who gets it.
- **Messages**: 194 lines across 15 topics (water, breakfast, lunch, dinner, food, medicine,
  exercise, walk, sleep, wake up, teeth, skincare, study, break, anything else) and 6 styles.
  One is chosen at random each time and never the same line twice in a row. Your own message,
  if you type one, replaces the random ones.
- **Notification buttons**: ✓ Done · ⏰ Snooze (5/10/15) · ⋯ More (30 min, Skip this one, Pause today).
- **Card**: ON/OFF, Edit, Pause/Resume, Try it (sends a real notification now), Delete,
  next ring time, today's progress.
- **Quiet hours**: nothing rings in the window you set (can pass midnight).
- Up to 100 reminders (one system alarm each).

## Couples and privacy
- **Just me**: stored only on this phone, in a file for your account. Never uploaded; your
  partner cannot see it. It is **not** in cloud backups and is **lost if the app is
  uninstalled or the data cleared** (the app has Android backup switched off).
- **Partner / Both of us**: stored as a shared record, so it survives reinstalling and syncs.
  The partner's phone rings it; the sender sees "answered N today" from Done/Skip taps.
- Snooze, pause and skip are per phone. Only the sender can edit or delete a shared reminder
  (enforced in the app; the server allows either partner for this kind).

## Files
- `domain/Routines.kt`, `domain/RoutineMessages.kt`: pure logic and the message library.
- `notify/RoutineScheduler.kt`: storage, alarms, notification, buttons, safety worker.
- `ui/RoutinesUi.kt`: screen and editor. Hooks: `TwoVerseApp`, `Background.kt` (BootReceiver),
  `MainActivity`, `MainScreen`, `MoreScreen`, `AndroidManifest.xml`.
- `supabase/migrations/0009_routines.sql`.
- `app/src/test/.../RoutinesTest.kt`.

## Phone checklist (A = your phone, B = partner's)
| # | Test | Expected | Result |
|---|---|---|---|
| 1 | Create "Drink Water", every 30 min, 8 AM–10 PM, Funny | Card shows next ring; **Try it** shows a notification with 3 buttons | |
| 2 | Make one for 5 min from now, close Amoria, lock the phone | Rings on time | |
| 3 | Leave it ringing 20 min at 5-min interval | Correct spacing, no doubles, new wording each time | |
| 4 | Restart the phone, wait for next ring time | Still rings; missed note only if a ring was missed | |
| 5 | Edit interval 30→60 min | Old times stop, new ones ring | |
| 6 | Pause, then Resume; switch OFF/ON | Silent while paused/off, back after | |
| 7 | Snooze 5, 10, 15, 30; Skip; Pause today | Rings again after snooze; skipped one is silent; paused resumes tomorrow | |
| 8 | Quiet hours covering a ring | That ring is silent | |
| 9 | Change phone time zone | Rings at same clock time in new zone | |
| 10 | Battery saver on, app swiped away | Note result; follow the on-screen battery fix if late | |
| 11 | A creates one "Just me"; look on B | B cannot see it | |
| 12 | A creates one for B (after running 0009) | B's phone rings it; A sees "answered" after B taps Done | |
| 13 | Delete a reminder with one pending | No notification for it afterwards | |
