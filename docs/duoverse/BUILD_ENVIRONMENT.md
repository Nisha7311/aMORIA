# DuoVerse build environment (2026-12-05)

[V] verified, [W] web search or page read, [U] unknown.

## Constraint

The development laptop is an office laptop. The owner cannot install Unity Hub, the
Unity Editor, Android SDK/NDK or other software needing administrator access. This
supersedes "Unity: install on this PC" and "What Phase 1 needs from you", item 1, in
[PHASE0_BASELINE.md](PHASE0_BASELINE.md).

## What exists now

- [V] No Unity Hub or Editor. No Android NDK.
- [V] A portable JDK 17, Gradle and Android SDK (build tools 34 and 35) installed
  earlier without administrator rights, in a temporary folder that cleanup may erase.
  They build Amoria. They cannot build a Unity game. Whether office policy allows them
  is for the owner to check.
- [V] `dist/Amoria-0.6.1-debug.apk` passes `apksigner verify` (v2 scheme), signed by
  the Android debug key (SHA-256 starts `226affed`). It contains no game.
- [V] The Git repository has no remote.

## Options for building the Unity game

| Option | Needs Unity on a computer you control? | Notes |
|---|---|---|
| Unity Build Automation (Unity's cloud) | [U] Believed not, unconfirmed | Preferred candidate |
| GitHub Actions + GameCI | **Yes**: a Personal licence file is made with Unity Hub [W] | Ruled out without a personal computer |
| Personal computer with Unity | Yes | Most reliable; needed for good scene and vehicle tuning |

### Unity Build Automation facts

- [W] Monthly free minutes. The pricing page lists 200 Windows (Micro), 100 Linux
  (Micro) and 100 Mac (Standard); a Unity forum post names the Windows tier Standard.
  A card is needed only to continue past the limits; without one, builds are blocked.
  https://unity.com/products/pricing-updates
  https://discussions.unity.com/t/unity-devops-updates-in-2026/1711090
- [W] An Android release keystore can be uploaded in the dashboard; development builds
  can use an auto-generated debug keystore.
  https://docs.unity.com/en-us/build-automation/sign-build-artifacts/sign-an-android-application
- [U] That a Unity Personal account is covered; which free machine type builds Android;
  current steps for connecting GitHub; whether a project never opened in an Editor
  builds; how long one build takes.

## Needs the owner's decision or permission before anything starts

1. Employer permission to work on a personal project on the office laptop, to upload
   code from it to personal cloud accounts, and to copy an APK from it to personal
   phones.
2. A Unity account and acceptance of Unity's terms (owner's action; a phone works).
3. A private Git repository holding **only the game project**. Amoria's source,
   `local.properties` and signing key are not needed for Phase 1.

## Phase 1 plan under this constraint

- Game project written as text files (C#, package manifest, build script that creates
  the scene), in `duoverse-unity/`. Existing Amoria files are not modified.
- Output is a temporary **developer test APK** with its own application ID, so it
  cannot overwrite Amoria. It is not a second consumer app and is retired once the
  game is inside Amoria (Phase 3).
- Without an Editor, every change is tested by a cloud build and an install on a phone.
  Expect slow iteration and simple visuals.

## Open risk for Phase 3 (one APK)

[U] Packaging Unity into Amoria needs Unity's Android library export, then an Amoria
build signed with the **existing** key so phones can upgrade without losing data.
Whether Build Automation can produce that export is unconfirmed. Do not upload the
existing signing key anywhere without a separate, explicit decision.

## Decision (2026-12-05): DuoVerse paused

Asked whether the employer allows uploading this personal game project from the laptop
to the owner's own cloud accounts, the owner answered "No or unsure". Nothing is to be
uploaded and no cloud build is to be set up from this laptop.

Resume when either:
- a personal computer is available for Unity, or
- the employer has clearly given permission.

Phase 1 has not started. No game code or game APK exists.
