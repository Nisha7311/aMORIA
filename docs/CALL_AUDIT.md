# Calling audit (version 0.4.1)

**Status: not fixed until real calls succeed on two phones.** No device test has
been possible from the development PC, so no cause below is proven.

## Findings

| # | Finding | Evidence | Action in 0.4.1 |
|---|---|---|---|
| 1 | No call relay (TURN) is configured. Many network pairs, especially with mobile data, cannot connect directly | Confirmed in the build settings; effect on your networks unmeasured | Relay settings and a network test in the app. **You need a relay account** |
| 2 | Incoming calls were noticed only on a live update or a 25 s tick, behind the full sync | Code review | Separate 2.5 s call check |
| 3 | A signal being handled could be abandoned if the screen's task was cancelled, losing an answer | Code review | Handling can no longer be cancelled midway |
| 4 | Calling each other at the same moment made both "busy" | Code review | One call wins |
| 5 | A late error from an old call could end a new one | Code review | Errors are tied to their call |
| 6 | A dismissed permission dialog could count as allowed | Code review | Requires explicit grants |
| 7 | Local audio and video tracks were not released explicitly | Code review | Released |

Server check on 2026-12-05: the signalling function exists and refuses signed-out
callers. Offer/answer ICE candidates are sent complete inside the offer and answer
(no separate candidate messages), after waiting up to 8 s.

## Diagnose a failed call

In the app: **Chat → Calls → Connection check** (test, relay settings, call log).

In Supabase **SQL Editor** (signals are kept for about a day):

```sql
select created_at, type, left(sender::text, 4) as who, left(call_id::text, 4) as call,
       payload->>'sdp' like '%typ srflx%' as internet_route,
       payload->>'sdp' like '%typ relay%' as relay_route
from public.call_signals order by id desc limit 30;
```

| You see for one call | Meaning |
|---|---|
| nothing | The caller's phone never sent the call |
| `offer` only | The other phone never picked it up (app closed, no push, old version) |
| `offer`, `ringing` | It rang; it was not accepted |
| `offer`, `answer`, then `end` | Signalling worked; the media connection failed: relay or network |

## Relay setup

Create a free account with a TURN provider, copy its addresses, user name and
password into **Connection check** on both phones, tap **Save relay**, then **Test
this network**. A tick means the relay answers. Free allowances change and sources
disagree; check the provider's page, add no payment method, and expect video to use
far more of the allowance than voice.
