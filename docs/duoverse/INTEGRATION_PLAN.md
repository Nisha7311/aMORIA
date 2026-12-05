# DuoVerse inside Amoria: architecture and plan (2026-12-06)

Status (2026-12-06): **steps 1 to 5 done in Amoria 0.8.0 on branch `duoverse/integration`;`r`nbuilt and unit-tested, not yet tested on a phone. Steps 6 and 8 remain.**

## What was inspected

| Item | Amoria | Unity export (from the 0.2.0 build) |
|---|---|---|
| Android Gradle plugin / Gradle | 8.7.3 / 8.11.1 | 9.1.1 / 9.3.1 |
| compileSdk / minSdk | 35 / 26 | 36 / 26 |
| ABIs | arm64-v8a, armeabi-v7a | arm64-v8a only |
| NDK | none of its own | 27.2.12479018 |
| App ID | `com.twoverse.app` (0.7.0, code 11) | `com.duoverse.devtest` |
| Signing | debug key; `signing-backup/debug.keystore` matches the baseline (SHA-256 `22:6A:FF:ED...9B:78`) | a different debug key |
| Backend | Supabase auth, postgrest, realtime, storage | none |

Amoria 0.7.0 (`ef67ae1`) has never been compiled or tested.

## Architecture

- **Unity as a Library.** Unity exports `unityLibrary`; Amoria stays the only
  application. First attempt: build it into AAR files with Unity's own Gradle and let
  Amoria consume them, raising only `compileSdk` to 36. If the AAR demands a newer
  plugin, upgrade Amoria's Gradle, plugin, Kotlin and KSP on a separate branch.
- **Separate process.** A `GameActivity` (subclass of Unity's activity) runs in
  `:game`. A game crash or memory pressure cannot take Amoria down.
  `TwoVerseApp.onCreate` must do nothing in that process.
- **Navigation.** Home gains a Games card (artwork, "Enter Your Shared World", Play
  Now). Exit or Back from the lobby finishes the game activity and returns to the
  screen that opened it; Amoria's process and session are untouched.
- **Identity.** The session and refresh token stay in Kotlin. New migration
  `0009_duoverse.sql` and an Edge Function issue a single-use ticket after checking
  couple membership; Unity exchanges it for a short-lived game token only.
- **Data.** New `duo_*` tables with row-level security per couple. Existing tables,
  functions and migrations are not edited. The game keeps its local save and syncs it.
- **One APK.** Signed with the existing key so phones update without losing data.
  Add armeabi-v7a to the game build, or confirm both phones are 64-bit.

## Steps

1. Back up (Git bundle, key), branch `duoverse/integration`.
2. Build and test Amoria 0.7.0 unchanged. This is the baseline.
3. Export `unityLibrary`; prove it builds inside Amoria with a bare Games button.
4. Process separation, return navigation, lifecycle.
5. Games card artwork on Home.
6. Backend migration, ticket function, bridge.
7. Online two-player (below).
8. Test on both phones: the user's ten-point list, plus every Amoria module.

## Online multiplayer options

| | Supabase Realtime | Photon Fusion 2 |
|---|---|---|
| New account | none (Amoria's project) | owner creates one, accepts terms, gets an App ID and the SDK |
| Identity | existing couple accounts | needs an auth bridge |
| Smoothness | about 10 updates a second with smoothing; enough for two friends, not for tight contact racing | built for games, better |
| Limits | free-plan message quota; must be checked on the plan page | free tier by concurrent users; check |

Owner's choice (2026-12-06): Supabase Realtime. Implemented in test APK 0.4.0 with
room codes; identity through Amoria is still to be added.

## The 17 reference screens

"Racing build" means the code in the 0.3.0 test APK, which uses the racing universe
design, not this DuoVerse purple design.

| # | Screen | State |
|---|---|---|
| 1 | Main lobby (temple) | Not in this design; racing dashboard exists |
| 2 | Select character | Missing |
| 3 | Customise character | Missing |
| 4 | Garage | Working in the racing build; needs restyle |
| 5 | 38 districts map | Missing; only Thanjavur has a world |
| 6 | Thanjavur locations | Missing |
| 7 | Missions (story) | Missing; daily and weekly missions exist |
| 8 | Multiplayer lobby | Create and join room working in 0.4.0 (untested on phones); needs restyle |
| 9 | Player profile | Partly (King and Queen screen) |
| 10 | Inventory | Missing |
| 11 | Racing mode | Working in the racing build, on invented tracks |
| 12 | Survival mode (enemies) | Missing; current "Survival" is an elimination race |
| 13 | Co-op mission | Missing; couple race with an AI partner exists |
| 14 | Achievements and rewards | Working in the racing build; needs restyle |
| 15 | Settings | Partly |
| 16 | Loading screen | Missing |
| 17 | Pause menu | Working in races; needs settings entry |

## Art honesty

The reference panels are painted concept art with photographic people. With free
assets and code-built models the layout and colours can be matched closely; the
people, vehicles and temple will look clearly simpler. Realistic characters need
rigged models (for example from MakeHuman or Mixamo, which need the owner's own
download or account). Photographs or paintings are not to be pasted in as fake screens.
