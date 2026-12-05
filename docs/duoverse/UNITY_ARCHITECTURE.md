# Unity architecture and build instructions

**Never opened, compiled or built in Unity.** Expect compile errors and API fixes on
first open.

## Layout

```
duoverse-unity/
  Packages/manifest.json            URP 17.3.0, uGUI (confirm versions in the editor)
  ProjectSettings/ProjectVersion.txt  6000.3.29f1 (use the newest 6.3 LTS)
  Assets/DuoVerse/Core/             pure C#, tested: projection, polygons, roads, rules, sun
  Assets/DuoVerse/Runtime/          world builder, character, motorcycle, camera, touch, day/night
  Assets/DuoVerse/Editor/           scene builder, Android developer build
  Assets/DuoVerse/Art/              (empty) Character.prefab, Motorcycle.prefab
  Assets/DuoVerse/Generated/        created by the editor: scene, materials, URP asset
  Assets/Resources/Geo/             processed map data
```

## Scene (created by code)

`Sun` (day/night) · `World` (builds meshes at start) · `Camera` (orbit) · character
(controller) · motorcycle (rigid body, `Seat`) · `Systems` (bootstrap, ride) ·
`Touch controls`.

## Controls

Left stick: walk, run, steer, throttle, reverse. Right half drag: look.
USE: mount or dismount. JUMP. BRAKE.

## Not implemented

Art, animation controller, vehicle sounds and interiors, headlight and brake-light
objects (the script supports them), keyboard input, graphics settings, streaming,
multiplayer, missions, saving, Amoria integration.

## Build, on a permitted machine

1. Unity 6.3 LTS with Android Build Support, SDK, NDK and OpenJDK.
2. Open `duoverse-unity/`. Let Unity create metadata; commit the `.meta` files.
3. **Project Settings > Player > Active Input Handling: Both** (touch UI uses the old
   input module).
4. Fix compile errors.
5. Menu **DuoVerse > Create pilot scene**, press Play.
6. Menu **DuoVerse > Build developer test APK**, or headless:

```
Unity -batchmode -quit -projectPath duoverse-unity -buildTarget Android -executeMethod DuoVerse.EditorTools.BuildAndroid.Apk -logFile build.log
```

Output: `Builds/DuoVerse-devtest-0.1.0.apk`, ID `com.duoverse.devtest`, development
build signed with a debug key. It cannot overwrite Amoria and is retired at Phase 3.

Cloud build: set the project subfolder to `duoverse-unity` and the pre-export method to
`DuoVerse.EditorTools.BuildAndroid.Prepare`; confirm that the service honours it.

## Phone test sheet (for both phones; all currently untested)

| Check | Phone A | Phone B |
|---|---|---|
| Installs and opens | | |
| Roads and buildings match the reference map | | |
| Walk, run, jump, camera | | |
| Mount, drive, brake, reverse, dismount | | |
| Collision with buildings; no falling through ground | | |
| Day to sunset | | |
| Average and worst frame rate | | |
| Heat and battery after 20 minutes | | |
| Memory after 20 minutes | | |
| Pause, resume, back button | | |

## Later phases (design only)

- Multiplayer: a network layer under `Runtime/Net` (Photon Fusion 2, mode chosen by test).
- Amoria: Unity as a Library in a separate process; single-use ticket from Supabase.
