# Reminders, recurring expenses and partner nicknames (version 0.6.0)

## Update steps
1. Supabase **SQL Editor**: run any not yet run, in order: `0004`, `0005`, `0006`,
   then `0007_reminders_bills_nicknames.sql`.
2. Check the server scheduler exists (it should list `amoria-reminders`):
   ```sql
   select jobname, schedule, active from cron.job;
   ```
   If `cron` does not exist, enable **pg_cron** under Database → Extensions and run
   `select cron.schedule('amoria-reminders', '* * * * *', 'select public.run_due_reminders(now())');`
3. Install `dist/Amoria-0.6.0-debug.apk` over the old app on both phones. Open it once
   and allow notifications.

## How a reminder reaches a phone
- **Each phone's own alarm**, set from the synchronised schedule: works with the app
  closed and without internet, for schedules the phone has already received.
- **The server**, every minute: queues a notification, delivered by push. This needs
  the earlier Firebase steps (`notify` function and webhook) to be working.
- A shared key means one reminder is shown once, whichever arrives first.
- A schedule created on one phone reaches the other at once with push; otherwise at
  its next sync (about 15 minutes when closed). A reminder due sooner than that may
  be late without push.

## Buttons
- Bill: **✓ Paid** records one expense for that bill and period; **Snooze for Later**
  moves it to tomorrow at the same time and spends nothing.
- Love reminder: **Mark as Done**, **Snooze** (then 5, 10 or 30 minutes), **Reply**.
  Tapping the notification opens chat. Android shows at most three buttons.
- Buttons work without opening the app and offline; changes upload later.

## Rules
- Only the sender can edit or delete a love reminder. Either partner can manage bills.
- Bills without a due date never ring. Months before a bill was set up are not overdue.
- Times follow the time zone of the phone that saved the schedule.
- Server notification text shows amounts in ₹.
- A reminder missed by more than 12 hours is not rung late; it shows as Missed.
- Force-stopping the app, or strict battery saving, can stop notifications.

## Partner nickname
**More → Partner Nickname**. Stored for the couple; both phones show it. Account
names, logins and record ownership are unchanged. An edit based on an outdated value
is refused. Needs a connection.

## Tested on the development PC
Rules and scheduler (database tests with time-controlled runs), and the notification
buttons in a simulated Android (Robolectric): one expense per cycle after repeated
Paid, snooze without expense, 5/10/30 snooze, and refusal for another account.
**Not tested on phones**, and the scheduler has not run on your Supabase project.

## Two-phone test
| # | Test | Result |
|---|---|---|
| 1 | Bill due in a few minutes: notification on both, app closed | |
| 2 | Tap Paid: one expense appears on both phones | |
| 3 | Another bill: Snooze; no expense; rings next day | |
| 4 | Love reminder to partner in 20 minutes; Done, Snooze, Reply | |
| 5 | Airplane mode: tap Paid, reconnect | |
| 6 | Restart a phone; the next reminder still rings | |
| 7 | Set nicknames both ways; check Home, Chat, calls, notifications; restart | |
