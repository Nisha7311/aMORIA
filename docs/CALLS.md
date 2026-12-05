# Calls (version 0.4.0)

## Update steps
1. Supabase **SQL Editor**: run `supabase/migrations/0004_call_history.sql`. It adds
   call history and the "Ringing…" status. Until then calls are not saved to the
   shared history (they are retried after you run it).
2. Install `dist/Amoria-0.4.0-debug.apk` over the old app on **both** phones.
3. Each of you sets a picture under **More → Change profile picture**; it fills the
   other's call screen.

## Where
Chat → 📞 / 📹 to call; Chat → **Calls** for history and call-back.

## Behaviour and limits
- Rings for 45 s. Connecting gives up after 30 s; a dropped connection after 20 s.
- Keep Amoria on screen during a call. There is no background call service, so
  Android may cut the microphone or camera if you switch apps or lock the phone.
- A closed app rings only if instant push works. It shows a notification; tap it.
  It does not take over the lock screen.
- Some networks (often mobile data) need a TURN relay; see UPGRADE_0.2.md.
- If the partner turns the camera off, their video goes blank.

## Two-phone test
| # | Test | Expected | Result |
|---|---|---|---|
| 1 | Voice call A → B, accept | Photo full screen, timer runs, both hear | |
| 2 | Mute, speaker, end | Work on both | |
| 3 | Video call, accept | Both see each other; preview drags | |
| 4 | Flip camera, camera off | Works | |
| 5 | Decline | Caller sees "Call declined" | |
| 6 | Let it ring out | "No answer"; other side shows Missed | |
| 7 | Cancel before answer | Other side stops ringing, shows Missed | |
| 8 | Turn off Wi-Fi mid-call | Reconnecting…, then ends or recovers | |
| 9 | Same Wi-Fi, then both on mobile data | Connects, or says a relay is needed | |
| 10 | Calls tab on both | Type, direction, time, duration match | |
| 11 | App closed on B | Notification rings (needs push) | |
