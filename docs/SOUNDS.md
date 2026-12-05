# Sounds & Notifications (version 0.7.0)

**Status: written, not yet compiled or run.** The owner declined use of the portable build tools on the office laptop (2026-12-05), so a build waits for a permitted environment. Nothing below has passed a build, an
automated test or a phone test.

Where: **More → Sounds & Notifications**.

## Three different things
| Level | What Amoria can do |
|---|---|
| Inside Amoria | Previews, and the ringtone for a call that arrives while Amoria is on screen. Ring volume and vibration are Amoria's. Silent, vibrate and Do Not Disturb are respected. |
| Android notification channels | Everything while Amoria is not on screen. Each kind has a channel. Android fixes a channel's sound when it is made, so saving a new choice replaces the channel; "blocked" and importance are carried over. Anything changed later in Android settings wins, and the screen says so. Android sets the volume. |
| The whole phone | Only on request, per sound: needs "Modify system settings", then a confirmation. Built-in and imported sounds need Android 10 or newer; the phone's own sounds work on Android 8+. |

## Kinds
Voice calls and video calls (separate ringtones), chat messages, partner messages
(love notes and love reminders), missed calls, reminders, expenses, goals, tasks,
events, memories, pinned messages, other, game invitations, mission invitations and
game achievements.

The three game kinds have working channels and test buttons, but **nothing sends them
yet**: DuoVerse is not part of the app. See "DuoVerse".

## Storage
- Choices: SharedPreferences, one document per account, like appearance.
- Imported files: private copies in the app, up to 10 MB each. Android plays them
  through a read-only provider that serves only those files by random name. They are
  not uploaded and not part of the in-app backup. Uninstalling removes them.
- Sync: Amoria tones, sound/vibrate switches and ring volume copy to your own
  account (`user_preferences.sounds`, not readable by your partner). Imported and
  phone sounds stay on the phone that has them. "Show notification" switches stay
  on the phone.

## Update steps
1. Supabase **SQL Editor**: run `supabase/migrations/0008_sound_preferences.sql`.
   Without it everything works on the phone; only account sync waits.
2. Build, then install over the old app on **both** phones.

## Limits
- A closed app rings only if instant push works, with a notification that repeats the
  ringtone for up to 45 seconds. It does not take over the lock screen.
- If the caller gives up while the other phone is closed, that notification may ring
  until its 45 seconds end.
- Battery saving and some makers' settings can delay or silence alerts.
- Changing a sound several times makes Android show a "deleted categories" count in
  its notification settings. That is normal.
- Game invitation, mission and achievement channels are unused until DuoVerse arrives.

## DuoVerse
The Unity game is not built or connected, so no in-game audio settings exist yet. When
it sends events, the server only has to add a row to `public.notifications` with type
`game_invite`, `mission_invite` or `achievement`; the app already routes those to
their channels. The game will also need its own screen target added to `MainActivity`.

## Two-phone test (A and B)
| # | Test | Expected | A | B |
|---|---|---|---|---|
| 1 | Install over 0.6.1 | Signed in; earlier Android notification settings unchanged | | |
| 2 | Play and stop each Amoria tone and a phone sound | One at a time; stops on leaving | | |
| 3 | Import MP3, M4A, WAV, OGG; then a photo and a file over 10 MB | Audio imports and plays; others refused with a reason | | |
| 4 | Set a message tone, "Test notification now", then "in the background" | Chosen sound both times | | |
| 5 | Imported tone on a channel, test in the background | Imported sound plays | | |
| 6 | Different voice and video ringtones; call with Amoria open | Right ringtone, loops, stops on answer or decline | | |
| 7 | Call with Amoria in the background, then closed and locked (needs push) | One ringing notification; no double sound | | |
| 8 | During ringing: press Home, reopen | Switches between ringtone and notification, never both | | |
| 9 | Caller cancels | Ringing stops | | |
| 10 | Silent, vibrate, Do Not Disturb during a call | No sound where the phone forbids it | | |
| 11 | Sound off; vibrate on/off; ring volume | Each takes effect | | |
| 12 | Message from partner with Amoria in background while chat was open | Notification sounds | | |
| 13 | Missed call, love note, love reminder, task reminder | Each uses its own tone | | |
| 14 | Force stop, reopen; restart phone | Choices kept; imported sounds play | | |
| 15 | Delete an imported sound in use | Those kinds return to default | | |
| 16 | Android 13+: refuse notifications, then allow from the screen | Warning shown, then gone | | |
| 17 | Change a channel sound or block it in Android settings | Screen reports it; block survives a new choice | | |
| 18 | Set as phone ringtone, allow permission, call the phone normally | Phone uses it; restore in Android settings | | |
| 19 | Reinstall or second phone, same account | Amoria tones return; imported ones show default | | |
