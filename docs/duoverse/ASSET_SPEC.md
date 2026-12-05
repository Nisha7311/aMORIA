# Thanjavur pilot: asset inventory and environment specification

**No art asset has been acquired, created or downloaded.** Until prefabs exist at
`Assets/DuoVerse/Art/Character.prefab` and `Motorcycle.prefab`, the scene builder uses
bright pink objects named `DEV_PROXY`. A build using them does not meet Phase 1.

## Performance budget (starting targets; adjust after testing on the two phones)

| Item | Target |
|---|---|
| Frame rate | 30 fps steady |
| Visible triangles | under 500,000 |
| Draw calls | under 150 (SRP batcher, shared materials, atlases) |
| Textures | ASTC; 1024 px general, 2048 px for character and temple |
| Character | 15,000 to 30,000 triangles, 3 LODs, humanoid rig |
| Motorcycle | 15,000 to 25,000 triangles, 3 LODs |
| Temple | main tower LOD0 under 120,000 triangles |

## Pilot inventory

| # | Asset | Specification | Likely source | Status |
|---|---|---|---|---|
| 1 | Playable adult | Natural proportions; veshti and shirt, or saree / salwar; skin and face detail | Commission or paid licensed model | Missing |
| 2 | Animations | idle, walk, run, jump, sit-ride, mount, dismount; parameters `Speed`, `Grounded`, `Riding` | Motion library (verify licence) | Missing |
| 3 | Motorcycle | 100-150 cc Indian commuter style, no real brand marks; separate wheels, handlebar; lamps | Commission or licensed | Missing |
| 4 | Brihadeeswarar tower and mandapam | Granite; stepped tower with capstone, matched to mapped parts | Commission from reference photos | Massing only |
| 5 | Compound wall and gopurams | Granite and brick; openings where real | Commission | Massing only |
| 6 | Street buildings | Modular kit: 1 to 3 floors, flat concrete roofs with parapets, some Mangalore tile, shutters, grilles, thinnai porches | Modular kit | Missing |
| 7 | Shopfronts and signboards | Original Tamil and English signs; invented business names | Original artwork | Missing |
| 8 | Ground materials | Asphalt, red soil, granite paving, concrete, grass | Poly Haven (CC0) and similar | Missing |
| 9 | Vegetation | Coconut, neem, banyan, hedges; billboard LODs | Licensed pack | Missing |
| 10 | Water | Moat and tank shader | URP shader | Missing |
| 11 | Street props | Poles and wires, compound gates, carts, water drums, stalls | Kit | Missing |
| 12 | Sky | Morning, noon, sunset, night | Poly Haven HDRIs (CC0) | Missing |
| 13 | Audio | Temple bells, crows and mynas, street, scooter engine, footsteps | Record or licensed | Missing |

Poly Haven states its assets are CC0: https://polyhaven.com/faq . Every other source,
including motion libraries and model marketplaces, needs its licence read and recorded
per asset. Free listings for Indian clothing and vehicles found by search did not show
clear licences.

## Look of the place

- Light: hard tropical sun, warm low evening light, haze at distance.
- Palette: warm granite temple; painted plaster in cream, pale blue, green, pink; red soil.
- Streets: narrow residential lanes west of the moat, wider roads east and south
  (see the reference map).
- Culture: temple modelled respectfully; no combat or stunts inside the compound.
- Do not borrow Chettinad mansions or Kongu farmhouses for this area.

## Asset register (fill in for every file added)

| File | Author | Source URL | Licence | Attribution text | Added |
|---|---|---|---|---|---|

## Later regions

Kongu: tiled farmhouses, coconut groves, textile units. Hills: sloped roads, tea,
shola forest (needs elevation). Chettinad: mansions, courtyards, Athangudi tiles.
Coast: boats, harbours, thatch and concrete fishing settlements. North urban: dense
mid-rise, suburban rail. South dryland: thorn scrub, red and black soil.
