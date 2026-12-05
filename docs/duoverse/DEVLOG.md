# DuoVerse development log

## 2026-12-06: personal laptop

The owner states this is a personal laptop and authorised full development here. This
supersedes the office-laptop pause in BUILD_ENVIRONMENT.md and STATUS.md.

### Hardware

| Item | Found | Effect |
|---|---|---|
| Model | HP Laptop 15-db1xxx | |
| CPU | Ryzen 3 3300U, 4 threads | IL2CPP builds will be slow |
| RAM | 2 x 4 GB (5.9 GB usable) | Below comfortable for Unity. 2 x 8 GB is recommended |
| GPU | Vega 6 integrated | Editor play mode only at modest quality |
| Disks | 256 GB SSD (C:, 95 GB free at start), 1 TB HDD (D:) | Unity and project on C:; data and backups on D: |

### Installed (licence terms accepted with the owner's approval)

Git 2.56.1, Git LFS, Microsoft OpenJDK 17.0.21, Unity Hub 4.0.2, Unity CLI 1.3.0.
Unity 6000.3.30f1 with Android modules: install started, not yet confirmed.
Ollama was closed to free memory, with the owner's approval.

### Protection

- Work branch `duoverse/pilot-build`, created from `feature/sounds`.
- Git bundle, signing key and `local.properties` copied to `D:\DuoVerse\backups`
  (same laptop: an off-laptop copy is still needed).

### Owner decision: art budget

**Free assets only** (CC0 or attribution licences). Realistic quality is the goal;
where free assets cannot reach it, say so. Order: playable APK, then textures, sky
and lighting, then character, motorcycle, temple.

### Written before the first compile

Elevation converter (`tools/elevation.py`), terrain-following world, temple roof
shapes, scattered palms, jointed character with procedural animation, crouch,
motorcycle model with steering, wheels and lights, synthesised engine and ambience.
All models and sounds are made in code: developer art, **not** the realistic final art.

### Verified

Geometry tests: 24 of 24 passed.
Elevation: Copernicus GLO-30 tile (34,311,122 bytes) processed into a 161 x 161 grid,
10 m spacing, 18.9 m of estimated relief (48.8 to 67.7 m), steepest step 0.69 m per 10 m.

### First APK (01:38)

Unity 6000.3.30f1 built `duoverse-unity/Builds/DuoVerse-devtest-0.1.0.apk` on the first
attempt: 27,507,816 bytes, `com.duoverse.devtest`, arm64-v8a, min SDK 26, target 36,
debug-signed (v2), 16 KB alignment check passed. SHA-256 `9A7584B9...BE1D`.
Build time about 38 minutes. **Not yet run on any device.**

### Phone report

Owner reported on 2026-12-06 that the game runs. Phone model, second phone, controls,
frame rate, heat and memory: not yet reported.

### APK 0.2.0 (02:04): realism pass

CC0 textures, procedural sky, post-processing, tiered temple tower, house facades,
water banks, new trees, veshti. 38,292,664 bytes, same signing key as 0.1.0, signature
verified. Screenshots rendered on the computer; **not yet tested on a phone**.

### Racing universe request

Owner asked to turn the game into a racing universe (dashboard, 100+ vehicles, garage,
race modes, couple system, saving). The reference image was not attached.
Started: rules only (`Core/Racing`): 102 fictional vehicle definitions, unlocking,
upgrades, energy, quests, achievements, rewards, race tracking, save data.
33 of 33 tests passed outside Unity. Nothing of it is in an APK or visible in the game.

### APK 0.3.0 (02:25) and 0.4.0 (02:35): racing universe and online rooms

0.3.0: dashboard, 102 vehicles, garage, 11 race modes plus open world, progression and
saving. 38,874,861 bytes.

0.4.0: private two-player rooms over Supabase Realtime (owner chose Supabase), online
Street, Circuit, Drag and Off-road races, shared Thanjavur. 40,123,139 bytes, same
signing key as earlier test builds, signature verified. First 0.4.0 compile failed on a
type name clash (Pose); renamed.

Verified on this PC: geometry tests 24/24, racing rules 33/33, and two sockets joining
one random room with delivery both ways (about 50 ms); nothing was written to the
database. **Not verified: anything on a phone, including multiplayer between phones.**

The game build contains the project's publishable key (from the untracked
local.properties; Assets/Resources/online.json is ignored by Git). A room is protected
only by its code until the Amoria identity bridge exists. Public sign-ups were last
seen enabled and should be turned off.

### APK 0.5.0: player names

Owner asked to drop King and Queen and use the Amoria names. The titles are gone;
both names are editable in Settings and a partner's name arrives through the online
room. Reading them from Amoria itself waits for the integration. Racing tests 37/37,
including loading an older save. Signature verified; not tested on a phone.

### Phone report: multiplayer

Owner reported on 2026-12-06 that the two-player room connects (APK version taken to be
the latest sent, 0.5.0; not stated). Online race start, partner movement, results,
reconnection, frame rate and heat: not yet reported.

### Amoria 0.8.0 with DuoVerse (03:24, branch duoverse/integration)

Baseline first: Amoria 0.7.0 built unchanged for the first time; 111 of 111 tests
passed. The baseline APK had been signed with the wrong debug key (Unity had created
`%USERPROFILE%\.android\debug.keystore`); it was re-signed with the original key.
For Amoria builds set `ANDROID_USER_HOME` to a folder holding the original key.

Integrated: the game is packaged as `app/libs/unityLibrary-release.aar` (not in Git;
rebuild with the Unity method `BuildAndroid.Embedded`, then
`duoverse-unity/tools/package-game.ps1`). Games card on Home; game in process
`:game`; names, pair slot and a shared room code derived from the couple id are passed
as intent extras; no credential is passed. compileSdk 36, 64-bit only while the game
is included. APK 58,024,799 bytes, one launcher icon, original key (22:6A:FF:ED...),
113 of 113 tests passed. **Not yet installed or run on a phone.**

Still open: backend ticket check of identity (the room is a public channel named by a
code), server-side game data, release signing and minification.

### Open

| Item | Needs |
|---|---|
| Install and test on both phones | USB debugging, or copy the APK by hand |
| Check terrain against survey data or a site visit | Elevation is an estimate from a 30 m surface model |
| Amoria 0.7.0 build and tests | Android SDK from the Unity install |
| Phone tests | An APK; both phones with USB debugging |
| Realistic character, vehicles, temple | Free licensed models, or modelled in house |
