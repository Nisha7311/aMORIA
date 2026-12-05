# DuoVerse status (2026-12-05, branch `duoverse/phase-1`)

## Completed and verified here

- Thanjavur pilot map data downloaded, converted; reference map rendered and viewed.
- Pure geometry and sun code: 18 of 18 tests passed.
- Repository check: no change to Amoria app code, migrations or functions since the
  baseline; no secret files tracked; `git fsck` clean.
- Signed-out database probe: `items` refused (401); no `duo_players` table (404).

## Written but not verified

- Unity runtime and editor scripts, project settings and package list: never compiled.
- Build instructions: never followed.
- Asset and architecture specifications.

## Blocked

| Item | Needs |
|---|---|
| Compile, play, build any APK | Permitted Unity environment |
| Realistic character, motorcycle, temple, buildings, audio | Licensed or commissioned art |
| Two-phone game tests | An APK |
| Multiplayer (Phase 2) onward | Phase 1 approval |

## Phase 0: still open (owner)

| Item | State | How |
|---|---|---|
| New sign-ups | **Still allowed** | Supabase dashboard > Authentication > sign-up settings (a phone browser works) |
| Database export | Not confirmed | `supabase/tools/export_data.sql`; keep it only where you may store private data, not this laptop unless permitted |
| In-app backup | Not confirmed | Amoria > More > Your data, on a phone |
| Backup copy off this laptop | Not confirmed | Needs permission to move files |
| Restore test of the database | Not done | Second free Supabase project, before Phase 5 |
| Amoria on both phones | Not confirmed | Table below |
| Portable build tools permitted by IT | Unknown | Ask IT; not used while unknown |

## Amoria phone checks

| Check | Phone A | Phone B |
|---|---|---|
| Chat text, photo, voice note | | |
| Voice call, video call (different networks) | | |
| Push notification with app closed | | |
| Money entry syncs | | |
| Recurring bill: Paid and Snooze | | |
| Love reminder arrives | | |
| Partner nickname shows | | |
| Theme change persists | | |

## Decision needed

Ask your IT team, in writing: may this personal project be kept on the office laptop,
and may its game folder be uploaded to your own private repository and Unity's cloud
build service? "Yes" opens the cloud trial. "No" means waiting for a computer you
control.
