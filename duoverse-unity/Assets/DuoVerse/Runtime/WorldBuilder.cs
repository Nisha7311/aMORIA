using System.Collections.Generic;
using DuoVerse.Core;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>Builds ground, roads, water and buildings from the pilot data. Footprints
    /// and road lines are mapped; facades and temple ornament are artist-created.</summary>
    public partial class WorldBuilder : MonoBehaviour
    {
        public TextAsset data, terrainData;
        public Material ground, road, wall, roof, water, landmarkStone;
        public Material paving, grass, trim, glass, door, plinth, gold, niche;
        public Material[] wallVariants;
        public float chunkSize = 120f, detailRadius = 520f;

        public GeoPilot Pilot { get; private set; }
        public TerrainGrid Terrain { get; private set; }

        const float RoadLift = 0.06f;

        public void Build()
        {
            Pilot = JsonUtility.FromJson<GeoPilot>(data.text);
            // Without an elevation file the ground is flat.
            GeoTerrain t = terrainData != null ? JsonUtility.FromJson<GeoTerrain>(terrainData.text)
                : new GeoTerrain { min_x = -800, min_z = -800, spacing = 10, size = 161, heights = new float[161 * 161] };
            Terrain = new TerrainGrid(t.min_x, t.min_z, t.spacing, t.size, t.heights);
            // Halve the spacing so that water banks follow their outlines more closely.
            int size = t.size * 2 - 1;
            float[] fine = new float[size * size];
            for (int r = 0; r < size; r++)
                for (int c = 0; c < size; c++)
                    fine[r * size + c] = Terrain.Sample(t.min_x + c * t.spacing / 2, t.min_z + r * t.spacing / 2);
            Terrain = new TerrainGrid(t.min_x, t.min_z, t.spacing / 2, size, fine);
            List<KeyValuePair<float[], float>> waters = CarveWater(fine);
            BuildGround();
            BuildFlatLayers(waters);
            BuildBuildings();
            BuildTemple();
        }

        /// <summary>Lowers the ground under mapped water, so tanks and the moat read as
        /// water bodies. Depths are invented and kept shallow enough to jump out of.</summary>
        List<KeyValuePair<float[], float>> CarveWater(float[] heights)
        {
            var waters = new List<KeyValuePair<float[], float>>();
            foreach (GeoArea a in Pilot.areas)
            {
                if (a.kind != "water") continue;
                float level = float.MaxValue;
                for (int i = 0; i + 1 < a.p.Length; i += 2)
                    if (Mathf.Abs(a.p[i]) < 800 && Mathf.Abs(a.p[i + 1]) < 800) level = Mathf.Min(level, Terrain.Sample(a.p[i], a.p[i + 1]));
                if (level < float.MaxValue) waters.Add(new KeyValuePair<float[], float>(a.p, level - 0.12f));
            }
            foreach (var w in waters)
                for (int r = 0; r < Terrain.Size; r++)
                    for (int c = 0; c < Terrain.Size; c++)
                    {
                        float x = Terrain.MinX + c * Terrain.Spacing, z = Terrain.MinZ + r * Terrain.Spacing;
                        if (PolygonMath.Contains(w.Key, x, z)) heights[r * Terrain.Size + c] = Mathf.Min(heights[r * Terrain.Size + c], w.Value - 0.5f);
                    }
            return waters;
        }

        void BuildGround()
        {
            const int cells = 48;
            int count = Terrain.Size - 1;
            for (int r0 = 0; r0 < count; r0 += cells)
                for (int c0 = 0; c0 < count; c0 += cells)
                {
                    MeshBatch b = new MeshBatch();
                    for (int r = r0; r < Mathf.Min(r0 + cells, count); r++)
                        for (int c = c0; c < Mathf.Min(c0 + cells, count); c++)
                        {
                            Vector3 sw = Node(c, r), se = Node(c + 1, r), nw = Node(c, r + 1), ne = Node(c + 1, r + 1);
                            b.Flat(sw, ne, se);
                            b.Flat(sw, nw, ne);
                        }
                    b.Build("Ground " + c0 + "," + r0, transform, ground, true);
                }
        }

        Vector3 Node(int c, int r)
        {
            return new Vector3(Terrain.MinX + c * Terrain.Spacing, Terrain.At(c, r), Terrain.MinZ + r * Terrain.Spacing);
        }

        void BuildFlatLayers(List<KeyValuePair<float[], float>> waters)
        {
            MeshBatch roads = new MeshBatch(), pools = new MeshBatch();
            ChunkSet covers = new ChunkSet(chunkSize);
            int layer = 0;
            foreach (GeoRoad r in Pilot.roads)
            {
                float[] line = TerrainGrid.Densify(r.p, 4f);
                float[] v = RoadRibbon.Vertices(line, r.width);
                if (v == null) continue;
                // Tiny per-road offset avoids flicker where roads overlap.
                float lift = RoadLift + (layer++ % 8) * 0.003f;
                int[] t = RoadRibbon.Triangles(line.Length / 2);
                for (int i = 0; i < t.Length; i += 3)
                    roads.Flat(OnGround(v, t[i], lift), OnGround(v, t[i + 1], lift), OnGround(v, t[i + 2], lift));
            }
            foreach (var w in waters)
            {
                Cap(pools, w.Key, w.Value);
                Embankment(covers, w.Key, w.Value);
            }
            foreach (GeoArea a in Pilot.areas)
            {
                // Paving inside the temple compound is artist-chosen; parks are grassed.
                if (a.kind == "place_of_worship") Cover(covers, paving, a.p, 0.03f);
                else if (a.kind == "leisure:park" || a.kind == "landuse:recreation_ground") Cover(covers, grass, a.p, 0.02f);
            }
            roads.Build("Roads", transform, road, true);
            pools.Build("Water", transform, water, false);
            covers.Build(transform, plinth);
        }

        /// <summary>Low stone edge around water. Artist-added.</summary>
        void Embankment(ChunkSet set, float[] outline, float level)
        {
            float[] line = TerrainGrid.Densify(outline, 6f);
            for (int i = 0; i + 3 < line.Length; i += 2)
            {
                Vector2 a = new Vector2(line[i], line[i + 1]), b = new Vector2(line[i + 2], line[i + 3]), d = b - a;
                if (a.magnitude > detailRadius || d.magnitude < 0.2f) continue;
                set.At(a.x, a.y, plinth).Box(new Vector3((a.x + b.x) / 2, level - 0.3f, (a.y + b.y) / 2),
                    new Vector3(d.magnitude / 2 + 0.2f, 0.65f, 0.45f), Mathf.Atan2(-d.y, d.x) * Mathf.Rad2Deg);
            }
        }

        /// <summary>Drapes a surface over the ground inside an outline.</summary>
        void Cover(ChunkSet set, Material m, float[] outline, float lift)
        {
            float minX = float.MaxValue, maxX = float.MinValue, minZ = float.MaxValue, maxZ = float.MinValue;
            for (int i = 0; i + 1 < outline.Length; i += 2)
            {
                minX = Mathf.Min(minX, outline[i]); maxX = Mathf.Max(maxX, outline[i]);
                minZ = Mathf.Min(minZ, outline[i + 1]); maxZ = Mathf.Max(maxZ, outline[i + 1]);
            }
            const float s = 2.5f;
            for (float x = Mathf.Floor(minX / s) * s; x < maxX; x += s)
                for (float z = Mathf.Floor(minZ / s) * s; z < maxZ; z += s)
                {
                    if (!PolygonMath.Contains(outline, x + s / 2, z + s / 2)) continue;
                    set.At(x, z, m).Quad(Lifted(x, z, lift), Lifted(x, z + s, lift), Lifted(x + s, z + s, lift), Lifted(x + s, z, lift));
                }
        }

        Vector3 Lifted(float x, float z, float lift) { return new Vector3(x, Terrain.Sample(x, z) + lift, z); }

        void BuildBuildings()
        {
            ChunkSet set = new ChunkSet(chunkSize);
            Material[] walls = wallVariants != null && wallVariants.Length > 0 ? wallVariants : new[] { wall };
            List<float[]> compounds = new List<float[]>();
            foreach (GeoArea a in Pilot.areas) if (a.kind == "place_of_worship") compounds.Add(a.p);
            foreach (GeoBuilding b in Pilot.buildings)
            {
                if (b.replaced_by_parts) continue;
                float[] p = Oriented(PolygonMath.Clean(b.p));
                if (p.Length < 6) continue;
                Vector2 c = Centre(p);
                float floor = Terrain.LowestUnder(p);
                float top = floor + b.height;
                bool sacred = false;
                foreach (float[] area in compounds)
                    sacred |= PolygonMath.Contains(area, c.x, c.y) || PolygonMath.Contains(area, p[0], p[1]);
                foreach (GeoPart part in Pilot.parts)
                {
                    if (part.min_height < 10f) continue;
                    Vector2 over = Centre(part.p);
                    sacred |= PolygonMath.Contains(p, over.x, over.y);
                }
                Material skin = sacred ? landmarkStone : walls[Mathf.Abs(b.id.GetHashCode() % walls.Length)];
                Walls(set.At(c.x, c.y, skin), p, floor - 0.6f, top);
                Cap(set.At(c.x, c.y, sacred ? landmarkStone : roof), p, top);
                if (sacred) StoneTrim(set, p, floor, top);
                else
                {
                    // Parapet, plinth, doors and windows: artist-added, typical of flat-roofed houses.
                    if (b.height < 14f) Walls(set.At(c.x, c.y, skin), p, top, top + 0.55f, true);
                    if (c.magnitude < detailRadius) Facade(set, p, floor, b.height, b.id.GetHashCode());
                }
            }
            List<Material> solid = new List<Material>(walls);
            solid.Add(wall); solid.Add(roof); solid.Add(landmarkStone);
            set.Build(transform, solid.ToArray());
        }

        void Facade(ChunkSet set, float[] p, float floor, float height, int seed)
        {
            int n = p.Length / 2, front = 0;
            float longest = 0;
            for (int i = 0; i < n; i++)
            {
                float len = Vector3.Distance(At(p, i, 0), At(p, (i + 1) % n, 0));
                if (len > longest) { longest = len; front = i; }
            }
            int floors = Mathf.Max(1, Mathf.RoundToInt(height / 3.2f));
            float storey = height / floors;
            for (int i = 0; i < n; i++)
            {
                Vector3 a = At(p, i, 0), along = At(p, (i + 1) % n, 0) - a;
                float len = along.magnitude;
                if (len < 2.2f) continue;
                along /= len;
                Vector3 outward = new Vector3(along.z, 0, -along.x);
                MeshBatch band = set.At(a.x, a.z, trim);
                Panel(set.At(a.x, a.z, plinth), a, along, outward, len / 2, floor - 0.4f, len, 0.85f, 0.025f);
                Panel(band, a, along, outward, len / 2, floor + height - 0.16f, len, 0.3f, 0.03f);
                for (int f = 1; f < floors; f++) Panel(band, a, along, outward, len / 2, floor + f * storey - 0.07f, len, 0.14f, 0.03f);
                int count = Mathf.Min(7, Mathf.FloorToInt((len - 0.4f) / 2.3f));
                if (count < 1) continue;
                float spacing = len / count;
                for (int f = 0; f < floors; f++)
                    for (int k = 0; k < count; k++)
                    {
                        float s = (k + 0.5f) * spacing, baseY = floor + f * storey;
                        if (f == 0 && i == front && k == count / 2)
                        {
                            float h = Mathf.Min(2.3f, storey - 0.4f);
                            Panel(band, a, along, outward, s, baseY, 1.42f, h + 0.14f, 0.04f);
                            Panel(set.At(a.x, a.z, door), a, along, outward, s, baseY, 1.16f, h, 0.065f);
                            Panel(band, a, along, outward, s, baseY, 0.04f, h, 0.08f);
                            Slab(set.At(a.x, a.z, plinth), a, along, outward, s, baseY + 0.16f, 1.7f, 0.55f, 0.02f);
                            Slab(band, a, along, outward, s, baseY + h + 0.35f, 1.9f, 0.7f, 0.14f);
                            continue;
                        }
                        float sill = baseY + 0.95f, tall = Mathf.Min(1.25f, storey - 1.4f);
                        if (tall < 0.5f || ((seed >> ((i + k + f) % 24)) & 7) == 0) continue;
                        Panel(band, a, along, outward, s, sill - 0.09f, 1.18f, tall + 0.18f, 0.04f);
                        Panel(set.At(a.x, a.z, glass), a, along, outward, s, sill, 1.0f, tall, 0.055f);
                        Panel(band, a, along, outward, s, sill, 0.05f, tall, 0.07f);
                        Panel(band, a, along, outward, s, sill + tall * 0.55f, 1.0f, 0.04f, 0.07f);
                        Slab(band, a, along, outward, s, sill + tall + 0.2f, 1.45f, 0.45f, 0.09f);
                    }
            }
        }

        /// <summary>Flat panel standing proud of a wall that starts at a and runs along.</summary>
        static void Panel(MeshBatch batch, Vector3 a, Vector3 along, Vector3 outward, float s, float y, float width, float height, float proud)
        {
            Vector3 l = a + along * (s - width / 2) + outward * proud + Vector3.up * y;
            Vector3 r = l + along * width, up = Vector3.up * height;
            Vector2 ua = new Vector2(s - width / 2, y), ur = new Vector2(s + width / 2, y), top = new Vector2(0, height);
            batch.Triangle(l, l + up, r + up, ua, ua + top, ur + top);
            batch.Triangle(l, r + up, r, ua, ur + top, ur);
        }

        /// <summary>Sun shade or step: a thin sloping slab projecting from a wall.</summary>
        static void Slab(MeshBatch batch, Vector3 a, Vector3 along, Vector3 outward, float s, float y, float width, float reach, float drop)
        {
            Vector3 l = a + along * (s - width / 2) + Vector3.up * y, r = l + along * width;
            Vector3 ol = l + outward * reach - Vector3.up * drop, oe = r + outward * reach - Vector3.up * drop;
            batch.Flat(l, r, oe); batch.Flat(l, oe, ol);
            batch.Flat(l, oe, r); batch.Flat(l, ol, oe);
            Vector3 lip = Vector3.up * 0.07f;
            batch.Quad(ol - lip, ol, oe, oe - lip);
        }

        Vector3 OnGround(float[] v, int i, float lift)
        {
            return new Vector3(v[i * 2], Terrain.Sample(v[i * 2], v[i * 2 + 1]) + lift, v[i * 2 + 1]);
        }

        static Vector3 At(float[] v, int i, float y) { return new Vector3(v[i * 2], y, v[i * 2 + 1]); }

        static Vector2 Centre(float[] outline)
        {
            float[] p = PolygonMath.Clean(outline);
            Vector2 sum = Vector2.zero;
            for (int i = 0; i < p.Length; i += 2) sum += new Vector2(p[i], p[i + 1]);
            return sum / (p.Length / 2);
        }

        /// <summary>Counter-clockwise copy in the x/z plane.</summary>
        static float[] Oriented(float[] p)
        {
            if (PolygonMath.SignedArea(p) >= 0) return p;
            int n = p.Length / 2;
            float[] r = new float[p.Length];
            for (int i = 0; i < n; i++) { r[i * 2] = p[(n - 1 - i) * 2]; r[i * 2 + 1] = p[(n - 1 - i) * 2 + 1]; }
            return r;
        }

        static void Walls(MeshBatch batch, float[] outline, float bottom, float top, bool bothSides = false)
        {
            if (top - bottom <= 0.01f) return;
            float[] p = Oriented(outline);
            int n = p.Length / 2;
            float run = 0;
            for (int i = 0; i < n; i++)
            {
                int j = (i + 1) % n;
                Vector3 a = At(p, i, bottom), b = At(p, j, bottom), c = At(p, j, top), d = At(p, i, top);
                float len = Vector3.Distance(a, b);
                Vector2 ua = new Vector2(run, bottom), ub = new Vector2(run + len, bottom);
                Vector2 uc = new Vector2(run + len, top), ud = new Vector2(run, top);
                // Outward faces for a counter-clockwise outline.
                batch.Triangle(a, d, c, ua, ud, uc);
                batch.Triangle(a, c, b, ua, uc, ub);
                if (bothSides)
                {
                    batch.Triangle(a, c, d, ua, uc, ud);
                    batch.Triangle(a, b, c, ua, ub, uc);
                }
                run += len;
            }
        }

        static void Cap(MeshBatch batch, float[] outline, float y)
        {
            int[] t = PolygonMath.Triangulate(outline);
            if (t == null) return;
            // Triangulate returns counter-clockwise in x/z; Unity needs the reverse from above.
            for (int i = 0; i < t.Length; i += 3)
                batch.Flat(At(outline, t[i], y), At(outline, t[i + 2], y), At(outline, t[i + 1], y));
        }
    }
}
