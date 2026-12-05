# Amoria → DuoVerse: architecture and technology audit

Date: 2026-12-05. Scope: inspection only. No project file was changed.

**Labels used**

- **[V]** Verified in the project files, or by a signed-out read-only request to the live Supabase project.
- **[R]** Reported by the owner in conversation, or seen in the owner's screenshots.
- **[W]** From web search results today; check the official page before relying on it.
- **[E]** My estimate or recommendation.
- **[U]** Unknown.

Paths are relative to the `TwoVerse/` folder. `…/app/` means `app/src/main/java/com/twoverse/app/`.

---

## 0. Fix these before any DuoVerse work

| # | Finding | Evidence | Consequence |
|---|---|---|---|
| 1 | **The source code is not under version control** | [V] `git rev-parse` reports no repository | No history, no safe rollback |
| 2 | **The only copy of the source is in a temporary folder made for this Claude session** | [V] Project path is under `…\Claude\scratch-workspaces\…` | Deleting the session deletes the code |
| 3 | **The APK signing key is in a temporary directory** | [V] `…\Temp\claude\…\scratchpad\tools\android-user\debug.keystore` | If it is lost, new builds cannot install over the current app. Uninstalling erases on-phone data, including unsent changes |
| 4 | **The live database is behind the app** | [V] Signed-out probes: `set_display_name`, `set_partner_nickname` and tables `profile_changes`, `user_preferences`, `partner_names`, `reminder_deliveries` return "not found" | Migrations `0005`, `0006`, `0007` are not applied. In app 0.6.0, name changes and nicknames fail, themes are not saved to the account, and the server reminder scheduler does not exist |
| 5 | Whether `0004` is applied | [U] It only widens two constraints, which a signed-out probe cannot see | Call history may not be saving |
| 6 | New sign-ups are still allowed | [V] Auth settings: `disable_signup: false`, `mailer_autoconfirm: true` | Strangers with the app's public key can create accounts (they cannot join or read your couple space) |
| 7 | Existing features not confirmed on phones | [R] Last confirmations: linking, a test message, the 0.3.0 design. Calls were reported failing; push delivery was never confirmed; 0.4.1–0.6.0 results not reported | You have no verified baseline to detect regressions against |

---

## 1. Existing technology stack

### Frontend

| Item | Finding | Source |
|---|---|---|
| Application type | **Native Android only.** Not web, PWA, hybrid or iOS | [V] `settings.gradle.kts:16` includes `:app`, `:dbtest`; no web or iOS files |
| Language | Kotlin 2.1.0 | [V] `gradle/libs.versions.toml:3` |
| UI | Jetpack Compose, Material 3, Compose BOM 2024.12.01 | [V] `libs.versions.toml:5`, `app/build.gradle.kts:61-64` |
| Architecture | One activity; a ViewModel for session and couple; screens read shared state; string routes (no navigation library) | [V] `…/MainActivity.kt:23`, `…/ui/AppViewModel.kt`, `…/ui/MainScreen.kt:183-213` |
| Build | Gradle 8.11.1, Android Gradle Plugin 8.7.3, KSP, JDK 17 | [V] `gradle/wrapper/gradle-wrapper.properties:4`, `libs.versions.toml:2,4`, `app/build.gradle.kts:57` |
| Android levels | min 26, target and compile 35 | [V] `app/build.gradle.kts:23-28` |
| ABIs | arm64-v8a, armeabi-v7a | [V] `app/build.gradle.kts:39` |
| Version / package | 0.6.0 (code 9), `com.twoverse.app` | [V] `app/build.gradle.kts:26-30` |
| Release state | Debug builds only; minification off; no release signing | [V] `app/build.gradle.kts:44`, `dist/*-debug.apk` |
| Size | APK ≈ 36 MB; native libraries ≈ 11 MB (arm64) + 6 MB (v7a) | [V] `dist/Amoria-0.6.0-debug.apk` |
| Source size | ≈ 13,400 lines of Kotlin, SQL and TypeScript, tests included | [V] line count |

Key libraries [V] (`libs.versions.toml:6-19`, `app/build.gradle.kts:61-86`): Room 2.6.1, supabase-kt 3.0.3 (auth, postgrest, realtime, storage), Ktor/OkHttp 3.0.3, kotlinx serialization, WorkManager 2.10.0, Firebase Messaging 24.1.0, Stream WebRTC Android 1.3.8, Coil 2.7.0, ZXing 3.5.3, Google code scanner 16.1.0.

### Backend

| Item | Finding | Source |
|---|---|---|
| Platform | Supabase (hosted PostgreSQL, Auth, REST/RPC, Realtime, Storage, Edge Functions) | [V] `…/data/SupabaseBackend.kt:62-66`, `supabase/` |
| Custom server | None. Logic is SQL functions plus one Deno/TypeScript Edge Function | [V] `supabase/migrations/*.sql`, `supabase/functions/notify/index.ts` |
| API style | PostgreSQL functions called as RPC, a few direct table reads | [V] `SupabaseBackend.kt:47-221` |
| Realtime | Supabase Realtime on `activity_log`, `items`, `notifications`, `call_signals`, `partner_names` | [V] `SupabaseBackend.kt:240-241` |
| Polling | Call signals every 2.5 s and sync every 25 s while open; background sync every 15 min | [V] `…/ui/MainScreen.kt:127,138`, `…/notify/Background.kt:49` |
| Deployment | SQL pasted into the dashboard by hand; function deployed through the dashboard editor. No CI/CD | [V] no CI files; [R] owner's steps |
| Region | Chosen by the owner at project creation | [U] |

---

## 2. Application architecture

```
┌──────────────────────── Android app (Kotlin, one APK) ─────────────────────────┐
│ Compose screens ── AppViewModel ── Backend (interface) ──┐                     │
│        │                                                 │                     │
│        └── Space ── SyncEngine ── ContentRemote ─────────┤ SupabaseBackend     │
│                       │                                  │        │            │
│                       └── Room (offline copy + queue)    │        │            │
│ Notifications · AlarmManager · WorkManager · WebRTC      │        │            │
└──────────────────────────────────────────────────────────┴────────┼────────────┘
                                                                    │ HTTPS / WSS
        Supabase: Auth · PostgreSQL + RLS · RPC · Realtime · Storage · Edge "notify"
                                                                    │
                                     Firebase Cloud Messaging ◄─────┘ (delivery only)
        WebRTC media: phone ◄──► phone (STUN: Google; TURN relay: entered in the app)
```

Sources [V]: `…/data/Backend.kt:6-40`, `…/data/sync/Sync.kt:57-86`, `…/data/sync/SyncEngine.kt`, `…/data/RoomSnapshotCache.kt`, `…/call/CallManager.kt:87,488-490`, `supabase/functions/notify/index.ts`. A test keeps all Supabase imports inside one file (`app/src/test/java/com/twoverse/app/PortabilityTest.kt`).

---

## 3. Authentication and database

### Authentication

| Item | Finding | Source |
|---|---|---|
| Provider | Supabase Auth, email and password only | [V] `SupabaseBackend.kt:140-155`; live settings: email on, phone and anonymous off |
| Tokens | Supabase access and refresh tokens (JWT), managed by supabase-kt. Token-based authentication is supported | [V] `SupabaseBackend.kt:132-135` session states; token format is Supabase's design |
| Session storage | The library's default app-private storage; no custom encryption | [V] no custom session manager in `SupabaseBackend.kt:62-66` |
| Backups of session | Android backup disabled | [V] `app/src/main/AndroidManifest.xml:22`, `res/xml/data_extraction_rules.xml` |
| Extra checks | Password re-entry for name or password change; other devices signed out on password change | [V] `SupabaseBackend.kt:203,231`, `…/ui/AccountChange.kt` |

### How the two users are linked

[V] `supabase/migrations/0001_accounts_and_couple_linking.sql`

- `profiles` (line 5) mirrors each auth user.
- `couple_spaces` (12) is the shared world.
- `couple_members` (20) has `slot` 1 or 2, unique per couple and per user: at most two people.
- `couple_invites` (30) and `invite_attempts` (41): one-time 24-hour codes with rate limiting; functions `create_invite` (122), `redeem_invite` (163).
- `my_couple_id()` (60) is the basis of row-level security.

### Schema (as written in the project)

| Table | Purpose | Defined in | Live? |
|---|---|---|---|
| profiles, couple_spaces, couple_members, couple_invites, invite_attempts, activity_log | Accounts, couple, history | `0001:5-56` | [V] RPCs respond |
| items (+ sequence `item_rev`), applied_ops, item_history | All module records and sync | `0003:4-48` | [V] `pull_items` responds |
| notifications, device_tokens, call_signals | Alerts, push tokens, call signalling | `0003:50-80` | [V] `send_signal` responds |
| profile_changes | Name-change audit | `0005:4` | **[V] Not applied** |
| user_preferences | Private appearance settings | `0006:3` | **[V] Not applied** |
| partner_names, reminder_deliveries | Nicknames, scheduler | `0007:13,158` | **[V] Not applied** |

- `items` is keyed by couple and id, with `kind` and a JSON `data` column. Kinds: message, reaction, receipt, quick, txn, category, budget, event, task, check, goal, progress, memory, sticker, call, recurring, cycle, nudge, nudgelog (`0007:5-8`).
- Storage bucket `media`: private, 25 MB per file, path `<couple id>/<file id>` (`0003:380-395`).
- On the phone: Room database version 2 with snapshot, item, operation queue, upload and cursor tables (`…/data/RoomSnapshotCache.kt:108`).
- There are **no down (rollback) migrations**. [V]

---

## 4. Existing module inventory

Navigation [V]: six bottom tabs Home, Chat, Money, Quick Add, Plans, More (`…/ui/Royal.kt:196-201`); Plans sub-routes plans, tasks, reminders, goals, events, trips, nudges (`…/ui/PlansScreen.kt:59`); also memories and themes (`MainScreen.kt:183-213`). Entry points: launcher activity (`AndroidManifest.xml:29`), notification targets (`MainActivity.kt:70`), push service and three receivers (`AndroidManifest.xml:40-49`).

| Module | Main files (`…/app/`) |
|---|---|
| Accounts, linking (QR/code) | `ui/Screens.kt`, `ui/AppViewModel.kt` |
| Home dashboard | `ui/HomeScreen.kt` |
| Chat, voice notes, stickers, media | `ui/ChatScreen.kt`, `ui/Media.kt` |
| Voice/video calls, history, connection check | `call/*`, `ui/CallUi.kt`, `ui/ConnectionCheck.kt` |
| Money, budgets, recurring expenses | `ui/MoneyScreen.kt`, `ui/BillsUi.kt`, `domain/Bills.kt` |
| Calendar, tasks, goals, events, trips | `ui/PlansScreen.kt`, `ui/Editors.kt` |
| Memories | `ui/MemoriesScreen.kt` |
| Love and care reminders | `ui/NudgesUi.kt`, `domain/Nudges.kt` |
| Theme store and fonts | `ui/ThemeStore.kt`, `ui/Theme.kt`, `ui/Sky.kt`, `domain/Appearance.kt` |
| Nicknames, profile pictures, account changes | `ui/NicknameUi.kt`, `ui/People.kt`, `ui/AccountChange.kt` |
| Backup and restore | `domain/Archive.kt`, `domain/Backup.kt`, `ui/BackupUi.kt` |
| Notifications and scheduling | `notify/*`, `domain/Targets.kt` |

Not present [V]: games, rewards or points, virtual pet, virtual home, shopping or health modules.

### Notifications and integrations

| Integration | Role | State |
|---|---|---|
| Firebase Cloud Messaging | Push delivery | [V] four client values set in `local.properties`; Edge Function answers 403 without its secret. [R] secrets and webhook created. **[U] delivery never confirmed** |
| AlarmManager, WorkManager | Local reminders, background sync | [V] `notify/Background.kt`; [U] behaviour on your phones |
| Google STUN | Call routing | [V] `CallManager.kt:490` |
| TURN relay (Metered) | Calls across difficult networks | [R] account made (screenshot showed a 500 MB free plan); [U] entered on phones, working, or credential replaced after being shown in a screenshot |
| Google code scanner, ZXing | Invite QR | [V] `libs.versions.toml:13-14` |

### Tests

[V] 100 automated tests passed at the last build in this session (`app/src/test`, `dbtest/src/test`; database tests use a local PostgreSQL with Supabase stubbed, `dbtest/src/test/resources/supabase_stub.sql`). No tests run on a physical device.

---

## 5. Mobile compatibility and Unity

- **Android:** native APK, installed by sharing the file. [V] `dist/`
- **iOS:** the app does not run on iOS. [V] There is no iOS project; the UI, notifications, alarms and calls use Android APIs. iOS would be a separate app. Unity can target iOS, but building needs a Mac, and Apple's developer programme is paid. [E]
- **Can Unity be integrated?** Yes, in principle, as *Unity as a Library*: include the exported `unityLibrary` Gradle module. [W] Documented limits: full-screen only, one runtime instance, and Unity does not control the host's lifecycle. Emulators are not supported. ([Unity docs](https://docs.unity3d.com/Manual/UnityasaLibrary-Android.html))
- **Minimum Android:** Unity 6.6 documentation states API 26, which matches Amoria; older 6.0 pages state 23. [W] ([requirements](https://docs.unity3d.com/Manual/android-requirements-and-compatibility.html))
- **[U]** The Gradle/AGP/NDK versions your chosen Unity 6 release needs, its 32-bit (v7a) support, your two phones' models, RAM and GPU, and whether Unity is installed or permitted on the development computer.

### Separate client or embedded?

| | Separate Unity app | Embedded (Unity as a Library) |
|---|---|---|
| Risk to Amoria | Very low | Build files, size, memory and crashes can all be affected |
| Install | Two APKs | One, much larger |
| Updates | Independent | Every game change ships Amoria |
| Sign-in | Needs a secure hand-over | Easier |
| Launch and return | Deep links both ways | Start a Unity activity; finish to return |

**Recommendation [E]:** build DuoVerse first as a **separate Unity client**. Define a small, versioned bridge now so it can be embedded later if size and performance allow.

### Launch and return design [E]

1. Amoria's DuoVerse button asks the server (new function) for a **single-use, short-lived game ticket** for the signed-in user.
2. Amoria opens `duoverse://start?ticket=…`; the game exchanges the ticket for a game session. Never pass the password or refresh token, and do not put long-lived tokens in a link.
3. Both apps verify each other (verified App Links, or a signature-protected intent).
4. On exit the game opens `amoria://duoverse/return`; Amoria reads results from the database, not from the link.
5. Invites reuse Amoria's `notifications` table and a new `duoverse` target (extend `MainActivity.kt:70`).

If embedded instead: run the Unity activity in its own process, let Kotlin keep the Supabase session, and give Unity only short-lived access through the bridge.

---

## 6. DuoVerse feasibility and recommended architecture

```
Amoria (unchanged core) ──ticket──► DuoVerse (Unity 6, C#)
     │                                  │              │
     │                                  │ gameplay     │ progress, rewards
     ▼                                  ▼              ▼
 Supabase (Auth, couple, new duo_* tables, functions)   Photon Cloud (Fusion 2)
```

- **Networking:** Photon Fusion 2. For two players, start in **host mode** (one phone is authoritative: better for vehicle physics and hit checks); shared mode is the alternative if host migration or a weak host phone is a problem. [E]
- **Private rooms:** session name derived on the server from `couple_id`; Photon custom authentication calls a Supabase Edge Function that checks the Supabase token and couple membership. [E]
- **Do not send live gameplay state through Supabase Realtime.** Use it for invites and results. [E]
- **Do not reuse the app's WebRTC calling for game voice** until calls are proven; consider Photon Voice later. [E]

| Feature | Feasibility on two mid-range phones [E] | Main difficulty | Complexity |
|---|---|---|---|
| Two-player online room | High | Reconnection, backgrounding | Low–medium |
| 1v1 battle arena | High | Lag compensation, controls, balance | Medium |
| Racing | High–medium | Vehicle physics synchronisation | Medium |
| Co-op missions | Medium | Mission scripting and saved state | Medium–high |
| Vehicle driving in a world | Medium | Entering/leaving, physics authority, streaming | High |
| Open-world exploration | Possible only as a **small, streamed world** | Art volume, memory, heat, download size | Very high |
| Progress and rewards sync | High | Preventing duplicates and edits | Low–medium |

### Progress and rewards [E]

New, additive tables (separate from `items`): `duo_players`, `duo_saves` (versioned), `duo_matches`, `duo_missions`, `duo_rewards` (unique per source event), `duo_inventory`, `duo_tickets`. Clients read under row-level security using `my_couple_id()`; rewards are written only by server functions with an idempotency key (the app already uses this pattern in `push_items` and `applied_ops`, `0003:34,112`). With the host on a player's phone, a determined player could still cheat; acceptable for a private couple game, but say so.

### New technology and services required

| Need | Option | Alternatives |
|---|---|---|
| Engine | Unity 6 LTS + Android Build Support, C# | Godot; staying native (not realistic for this scope) |
| Render pipeline | URP, mobile settings | |
| Networking | Photon Fusion 2 | Unity Netcode for GameObjects + Relay; Mirror or FishNet with a separate relay (not researched) |
| Content | Licensed or CC0 3D models, animation, audio | Commissioned art |
| Version control | Git with Git LFS for assets | |
| Server additions | New migrations, 2 Edge Functions (ticket, Photon auth) | |
| Devices | The two phones, plus a cheaper test phone | |

---

## 7. Infrastructure and costs

### Current

| Service | Plan | Limits |
|---|---|---|
| Supabase | [R] Free | [W] 500 MB database, 1 GB files, 5 GB egress, 2 projects, pauses after 7 idle days; Edge calls 500,000/month from a single source. Current usage [U] |
| Firebase | [R] Spark (no cost) | Used for push only |
| Metered TURN | [R] Free trial, 500 MB/month | Relay stops at the limit |
| Hosting, CI, store accounts | None | [V] none configured |

### Additional for DuoVerse

| Item | Expected cost for two players |
|---|---|
| Unity Personal | [W] Free while revenue and funding are under US$200,000; no runtime fee; splash screen optional in Unity 6 ([updates](https://unity.com/products/pricing-updates)) |
| Photon Fusion | [W] Free development plan of 20 CCU (non-commercial), or a free 100 CCU plan for one application; two players use 2 CCU ([pricing](https://doc.photonengine.com/photon/current/pricing), [announcement](https://blog.photonengine.com/?p=5466)). Next paid step seen: US$125/month for 500 CCU |
| Unity Relay (alternative) | [W] Free tier of 50 average CCU with a bandwidth cap, figures dated 2023 ([pricing FAQ](https://support.unity.com/hc/en-us/articles/4410136449812-How-is-the-Relay-Service-Priced)) |
| Supabase | Game saves are tiny: expected to stay free. [W] Pro is US$25/month if outgrown ([pricing](https://supabase.com/pricing)) |
| Game download hosting | Keep assets inside the APK. Downloading large asset packs from the free Storage tier would exhaust 1 GB / 5 GB quickly [E] |
| Art and audio | US$0 with free licensed assets; paid packs commonly tens to hundreds of dollars [E] |
| iOS (optional) | Mac plus Apple's annual developer fee (not researched today) |

**Expected running cost for a private two-person Android game: US$0 per month**, provided the free tiers and their terms stay as reported. "Free for life" cannot be guaranteed.

---

## 8. Integration risks and preservation

| Risk | Likelihood [E] | Affected files or areas | Mitigation |
|---|---|---|---|
| Loss of code or signing key | High until fixed | Everything | Section 0, items 1–3 |
| Gradle/AGP/Kotlin conflicts when embedding Unity | High | `settings.gradle.kts`, root and `app/build.gradle.kts`, `libs.versions.toml`, `gradle.properties` | Separate client first; embed in a branch |
| Manifest merge (activities, permissions, process) | Medium | `AndroidManifest.xml` | Review merged manifest |
| APK grows from 36 MB to hundreds of MB | High | Distribution, phone storage | Size budget; small world |
| Native library and memory pressure with WebRTC | Medium | `libs.webrtc`, `call/` | Separate process; end calls before play |
| Two Application classes / startup code | Medium | `…/TwoVerseApp.kt:57` | Skip Amoria startup in the game process |
| Database change breaks sync | Medium | `items` constraint, `push_items`, `get_snapshot` (redefined in `0002` and `0007`) | Only new `duo_*` tables; do not alter existing functions |
| Free-tier realtime or egress exhaustion | Low–medium | Whole app shares one project | Gameplay on Photon; monitor usage |
| Weakened security through the launch link | Medium | `MainActivity.kt` (exported) | Single-use tickets; validate input |
| Overheating and battery | High for open world | Device | 30 fps cap, quality tiers |
| Existing defects blamed on the integration | High | Calls, push, reminders | Verify a baseline first |

### Backup, migration and rollback [E]

1. **Code:** move the project to a permanent folder; `git init`; push to a private repository. `.gitignore` already excludes `local.properties` and keystores (`.gitignore`).
2. **Signing key:** copy the keystore to two safe places now; plan a release key before wider use. Changing keys requires uninstall and reinstall.
3. **Database:** export with `pg_dump` before every migration. The command in `docs/BACKUP.md` is **untested**; test a restore into a second free project.
4. **In-app backup:** it covers world name, history, `items` and files (`domain/Archive.kt`). It does **not** cover accounts, appearance settings, nicknames, name history or notification records.
5. **Migrations:** additive only, numbered after `0007`, each with a written rollback script (none exist today); try on the second project first.
6. **App rollback:** Android will not install a lower version code over a higher one without uninstalling. Roll back by rebuilding old code with a higher number.
7. **Feature switch:** hide the DuoVerse entry behind a server-readable flag so it can be turned off without a new APK.
8. **Regression gate:** run all tests and a two-phone checklist (`docs/TESTING.md`, `docs/CALLS.md`, `docs/REMINDERS.md`) before and after.

---

## 9. Estimated complexity [E]

Assumes one developer experienced in Unity and multiplayer, using bought or free art. These are rough ranges, not quotes.

| Work package | Effort |
|---|---|
| Safeguards and verified baseline (Phase 0) | 1–2 weeks |
| Bridge, ticket sign-in, new tables | 2–4 weeks |
| Networked two-player room, character, mobile controls | 3–6 weeks |
| 1v1 arena | 4–8 weeks |
| Racing and vehicles | 5–10 weeks |
| Co-op missions (first set) | 6–12 weeks |
| Small open world joining the above | 12–30+ weeks |
| Optimisation and device testing | 4–8 weeks |
| **Total** | **about 9–18 months** part of which can overlap |

Overall rating: **very high**, driven by game content and the open world, not by the Amoria connection (which is **medium**). Unity scenes, art and on-device tuning need the Unity editor and real phones; they cannot be produced or verified from the code audit alone.

---

## 10. Recommended roadmap [E]

| Phase | Goal | Exit test |
|---|---|---|
| 0 | Git, permanent folder, keystore copies; apply `0004`–`0007`; disable sign-ups; verify chat, push, calls, reminders on both phones | Checklists pass |
| 1 | Unity 6 project (separate repo); measure an empty URP build on both phones; choose host or shared mode | Stable 30 fps, known APK size |
| 2 | Two phones join a private room and move together over mobile data and Wi-Fi | 15-minute session, reconnect works |
| 3 | Amoria bridge: ticket launch, return, invite notification | Cannot be joined by a third account |
| 4 | Progress and reward tables and functions | Replayed results grant nothing twice |
| 5 | 1v1 arena (first real game mode) | Playable on both phones |
| 6 | Vehicles and racing | |
| 7 | Co-op missions | |
| 8 | Small open world | Within size, memory and heat budget |
| 9 | Decide whether to embed as a library | Only if build conflicts, size and memory are acceptable |

### Questions to answer before Phase 1 [U]

1. Models of both phones (RAM, Android version)?
2. Is iOS required?
3. Who builds the Unity content, and is Unity allowed on that computer?
4. Art style and budget?
5. Is a single large APK acceptable, or two apps?
6. Is this strictly private and non-commercial (affects which Photon free plan fits)?
