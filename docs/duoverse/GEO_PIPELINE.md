# Thanjavur pilot: geographic data and GIS-to-Unity pipeline (2026-12-05)

## Files (in `duoverse-unity/`)

| File | Content |
|---|---|
| `GeoData/raw/thanjavur_osm_overpass.json` | OpenStreetMap extract, 600 m around 10.7828 N, 79.1318 E |
| `GeoData/raw/thanjavur_osm_parts.json` | Temple `building:part` ways with heights |
| `Assets/Resources/Geo/thanjavur_pilot.json` | Processed data in local metres (x east, z north) |
| `GeoData/thanjavur_reference_map.png` / `.svg` | View A reference map |
| `tools/GeoConvert.cs`, `tools/GeoTests.cs` | Converter and tests; commands in the project README |

Licence: © OpenStreetMap contributors, ODbL 1.0. Attribution is shown on the map and
in the game's controls overlay. A distributed derived database must stay under ODbL.

## Queries (Overpass API)

Main extract:

```
[out:json][timeout:90];(way[building](around:600,10.7828,79.1318);relation[building](around:600,10.7828,79.1318); ... highway, water, waterway, landuse, leisure, walls, historic, places of worship ...);out geom;
```

Temple parts:

```
[out:json][timeout:60];(way(r:6668806);way["building:part"](around:600,10.7828,79.1318););out geom;
```

## Conversion result

| Layer | Count | Classification |
|---|---|---|
| Building outlines | 1203 (715 with first vertex inside 500 m) | OSM-mapped |
| Building heights | 9 from OSM; **1194 estimated** (1 to 3 floors, chosen from the OSM id) | mostly estimated |
| Temple 3D parts | 17, with mapped heights (main tower reaches 66 m) | OSM-mapped; roof shapes approximated |
| Road pieces | 118, 24.1 km; **all widths estimated** from road class | centre lines OSM-mapped |
| Areas | 33, including 9 water | OSM-mapped |
| Lines / points | 3 / 2 | OSM-mapped |

"OSM-mapped" means drawn by OpenStreetMap contributors. **Nothing has been field-verified
or checked against survey data.** No artist-created geographic detail exists yet.

Not converted: `relation/9762728` (a multi-site heritage grouping with no outline) and
the ring assembly of `relation/6668806` (its content is covered by the parts above).

## Tests run (no Unity needed)

18 of 18 passed: projection, polygon filling (including all 1203 real buildings,
filled area matching outline area), road strips, face direction, height and width
rules, sun position. These cover only `Assets/DuoVerse/Core`.

## Known gaps to check in the engine

- Terrain is a flat plane. No elevation is applied.
- Water has no depth or collision; the moat can be walked across.
- Bridges are drawn flat.
- Compound walls and gateways may block entrances that are open in reality.
- Road widths and nearly all heights need photographs or a site visit.

## Elevation (not yet downloaded)

Copernicus GLO-30 tile `N10_00_E079_00` answered with 34,311,122 bytes at
`https://copernicus-dem-30m.s3.amazonaws.com/Copernicus_DSM_COG_10_N10_00_E079_00_DEM/Copernicus_DSM_COG_10_N10_00_E079_00_DEM.tif`.
It is a surface model on a 30 m grid (includes buildings and trees), and reading it
needs a GeoTIFF library or GIS tool that is not on this laptop. For flat Thanjavur the
pilot stays flat; hill districts will need it. Required notice: see
https://dataspace.copernicus.eu/explore-data/data-collections/copernicus-contributing-missions/collections-description/COP-DEM

## Extra building outlines (optional, not downloaded)

Google Open Buildings v3 (CC BY 4.0 or ODbL) includes India. Files are large; fetch on
the build machine only if OSM outlines prove insufficient.
https://sites.research.google/gr/open-buildings/

## Statewide structure

- One processed file per tile (about 500 m), keyed by district and tile index, each with
  its own origin; the world origin shifts as the player travels (floating origin).
- Tiles load and unload around the player (Unity Addressables or additive scenes).
- Regional style set chosen per tile: north, Kongu, delta, south, hills, Chettinad, coast.
- State extracts (for example from Geofabrik) replace per-site Overpass queries.

## District coverage

All 38 districts: boundary relations found in OpenStreetMap (names counted, geometry
not downloaded or verified). **Thanjavur:** one pilot area has road, water and building
data converted. **Every district, including Thanjavur: 0 detailed 3D, 0 playable,
0 multiplayer-tested.** The other 37 have no road or building data imported.
