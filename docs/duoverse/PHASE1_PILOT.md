# DuoVerse Phase 1: inspection and pilot location proposal (2026-12-05)

[V] verified, [R] reported by the owner, [W] web search, [U] unknown.
Status: **pilot location approved. No Unity project, game code or game APK exists.**

## Inspection

| Item | Result |
|---|---|
| Branch | `duoverse/phase-0`; `main` and tag `baseline-amoria-0.6.1` at `b5f651f` [V] |
| Changes since baseline | Documents, two SQL tool scripts, one database test and its build input. No app or migration changes [V] |
| Git remote | none [V] |
| `Amoria_Phase0_Backup.zip` | Passes zip test; bundle records a complete history; its keystore equals `signing-backup/debug.keystore` [V] |
| Backup age | Bundle ends at `9d849e7`; later commits are not in it [V] |
| Backup copy off this laptop | [U] not confirmed |
| Database | `verify_state.sql` all true [R]. Export not confirmed [U] |
| New sign-ups | Still allowed (`disable_signup: false`) [V] |
| Phone tests (calls, push) | Not confirmed [U] |

**Phase 0 is therefore not complete.**

## Build tools (kept; nothing deleted or run for this inspection)

| Tool | Purpose |
|---|---|
| JDK 17.0.21 | Runs Gradle, signing tools |
| Gradle 8.11.1 and its cache | Builds Amoria |
| Android SDK: platform 35, build tools 34 and 35, platform-tools, cmdline-tools | Compiles and packages Amoria |
| `android-user` | Copy of the debug signing key location |

[V] They sit in a temporary folder and Amoria builds on this laptop depend on them.
[U] Whether office IT policy permits them. They are retained and not to be used again
until the owner confirms permission.

## Build environments

[V] No Unity here. No saved SSH connection and no cloud environment is set up in the
Claude app. **No approved Unity build environment exists today.** The owner earlier
answered "No or unsure" about uploading code from this laptop.

## Districts

[V] OpenStreetMap returned 38 district relations (`admin_level=5`) inside Tamil Nadu
on 2026-12-05, matching the required list (spelling differs, e.g. Sivagangai,
Thiruvallur, Thiruvarur, Tirupattur, Kanchipuram). Boundary geometry has not been
checked against an official source.

## Data sources

| Data | Source | Licence | Limits |
|---|---|---|---|
| Roads, water, boundaries, buildings | OpenStreetMap | ODbL, attribution | Coverage varies |
| Extra building outlines | Google Open Buildings v3 (includes India) | CC BY 4.0 or ODbL [W] | Machine-detected; no facades |
| Terrain | Copernicus DEM GLO-30 | Free with attribution notice [W] | 30 m grid; confirm tile availability [U] |

- https://sites.research.google/gr/open-buildings/
- https://dataspace.copernicus.eu/explore-data/data-collections/copernicus-contributing-missions/collections-description/COP-DEM

No Google Maps imagery or 3D content is to be extracted.

## Pilot candidates

[V] OpenStreetMap element counts within 700 m of each point, 2026-12-05.

| Site (centre) | Buildings | With height or levels | Road ways | Named | Historic |
|---|---|---|---|---|---|
| Thanjavur, Brihadeeswarar (10.7828, 79.1318) | 1806 | 9 | 161 | 28 | 2 |
| Kanniyakumari town (8.0830, 77.5480) | 212 | 11 | 261 | 24 | 3 |
| Kanadukathan, Chettinad (10.1725, 78.7810) | 117 | 0 | 125 | 12 | 1 |
| Mamallapuram (12.6190, 80.1940) | 79 | 1 | 190 | 22 | 21 |
| Gangaikonda Cholapuram (11.2063, 79.4488) | 6 | 1 | 36 | 5 | 1 |

## Pilot: Thanjavur, around Brihadeeswarar Temple (approved by the owner 2026-12-05)

- Far the most mapped buildings, so the most real footprints to match.
- One unmistakable landmark and flat terrain suited to motorcycle driving.
- Playable area: about 500 m radius, to stay within phone limits.
- Weaknesses: heights almost entirely missing (estimated); facades are artist-made;
  the temple needs a hand-made or properly licensed model and will be approximate;
  dense blocks are the hardest case for frame rate.
- Alternative: Mamallapuram (smaller landmark, coast, many historic features, few
  mapped buildings).

View A (geographic reference):
https://www.openstreetmap.org/#map=17/10.7828/79.1318

A packaged reference map needs the area's OpenStreetMap extract to be downloaded,
which has not been done.

## What open data does not provide

Building heights and facades, interiors, textures, realistic characters, Tamil
clothing, vehicle models and sounds. These must be made by a 3D artist or obtained
under a suitable licence. Photo-like quality across 38 districts is not something
open data and code alone will produce; district coverage must be reported honestly.

## Workflow once a permitted environment exists

1. Personal computer (preferred) with Unity 6 LTS and Android support.
2. Clone from the bundle or a private repository the owner is permitted to use.
3. Import footprints, roads and DEM for the approved area; record each object as
   verified, estimated or artist-made.
4. Character, motorcycle, camera, touch controls, daylight and sunset.
5. Build the APK, install on both phones, record results.
