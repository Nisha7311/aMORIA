using System.Collections.Generic;
using DuoVerse.Core;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>Builds ground, roads, water and building massing from the pilot data.
    /// Geometry is batched in square chunks so off-screen blocks can be culled.</summary>
    public class WorldBuilder : MonoBehaviour
    {
        public TextAsset data, terrainData;
        public Material ground, road, wall, roof, water, landmarkStone;
        public Material[] wallVariants;
        public float chunkSize = 120f;

        public GeoPilot Pilot { get; private set; }
        public TerrainGrid Terrain { get; private set; }

        const float RoadLift = 0.05f;

        public void Build()
        {
            Pilot = JsonUtility.FromJson<GeoPilot>(data.text);
            // Without an elevation file the ground is flat.
            GeoTerrain t = terrainData != null ? JsonUtility.FromJson<GeoTerrain>(terrainData.text)
                : new GeoTerrain { min_x = -800, min_z = -800, spacing = 10, size = 161, heights = new float[161 * 161] };
            Terrain = new TerrainGrid(t.min_x, t.min_z, t.spacing, t.size, t.heights);
            BuildGround();
            BuildFlatLayers();
            BuildBuildings();
            BuildLandmarkParts();
        }

        void BuildGround()
        {
            const int cells = 40;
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

        void BuildFlatLayers()
        {
            MeshBatch roads = new MeshBatch(), waters = new MeshBatch();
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
            foreach (GeoArea a in Pilot.areas)
                if (a.kind == "water") Cap(waters, a.p, Terrain.LowestUnder(a.p) + 0.12f);
            roads.Build("Roads", transform, road, true);
            waters.Build("Water", transform, water, false);
        }

        void BuildBuildings()
        {
            int styles = wallVariants != null && wallVariants.Length > 0 ? wallVariants.Length : 1;
            Dictionary<Vector3Int, MeshBatch[]> chunks = new Dictionary<Vector3Int, MeshBatch[]>();
            foreach (GeoBuilding b in Pilot.buildings)
            {
                if (b.replaced_by_parts) continue;
                int style = Mathf.Abs(b.id.GetHashCode() % styles);
                Vector3Int key = new Vector3Int(Mathf.FloorToInt(b.p[0] / chunkSize), Mathf.FloorToInt(b.p[1] / chunkSize), style);
                MeshBatch[] pair;
                if (!chunks.TryGetValue(key, out pair)) chunks[key] = pair = new[] { new MeshBatch(), new MeshBatch() };
                float floor = Terrain.LowestUnder(b.p);
                float top = floor + b.height;
                Walls(pair[0], b.p, floor - 0.3f, top);
                Cap(pair[1], b.p, top);
                // Parapet: artist-added detail, typical of flat-roofed houses.
                if (b.height < 14f) Walls(pair[0], b.p, top, top + 0.45f, true);
            }
            foreach (KeyValuePair<Vector3Int, MeshBatch[]> c in chunks)
            {
                Material m = wallVariants != null && wallVariants.Length > 0 ? wallVariants[c.Key.z] : wall;
                c.Value[0].Build("Walls " + c.Key, transform, m, true);
                c.Value[1].Build("Roofs " + c.Key, transform, roof, true);
            }
        }

        /// <summary>Temple massing from mapped parts. Roof curves are approximated and no
        /// carving or sculpture is represented.</summary>
        void BuildLandmarkParts()
        {
            if (Pilot.parts == null || Pilot.parts.Length == 0) return;
            GeoPart tallest = Pilot.parts[0];
            foreach (GeoPart p in Pilot.parts) if (p.height > tallest.height) tallest = p;
            Vector2 tower = Centre(tallest.p);
            float floor = Terrain.Sample(tower.x, tower.y);

            MeshBatch stone = new MeshBatch();
            foreach (GeoPart part in Pilot.parts)
            {
                float eaves = floor + part.height - part.roof_height;
                Walls(stone, part.p, floor + part.min_height - (part.min_height <= 0 ? 0.5f : 0f), eaves);
                if (part.roof_height <= 0.01f) { Cap(stone, part.p, floor + part.height); continue; }
                if (part.roof_shape == "skillion") Skillion(stone, part.p, eaves, part.roof_height, tower);
                else Dome(stone, part.p, eaves, part.roof_height);
            }
            stone.Build("Brihadeeswarar massing (approximate)", transform, landmarkStone, true);
        }

        /// <summary>One sloping face, rising toward the main tower.</summary>
        static void Skillion(MeshBatch batch, float[] outline, float eaves, float rise, Vector2 toward)
        {
            float[] p = Oriented(PolygonMath.Clean(outline));
            int n = p.Length / 2;
            Vector2 dir = (toward - Centre(p)).normalized;
            float min = float.MaxValue, max = float.MinValue;
            for (int i = 0; i < n; i++)
            {
                float d = Vector2.Dot(new Vector2(p[i * 2], p[i * 2 + 1]), dir);
                min = Mathf.Min(min, d); max = Mathf.Max(max, d);
            }
            Vector3[] top = new Vector3[n];
            for (int i = 0; i < n; i++)
            {
                float d = Vector2.Dot(new Vector2(p[i * 2], p[i * 2 + 1]), dir);
                top[i] = At(p, i, eaves + rise * (max - min < 0.01f ? 1f : (d - min) / (max - min)));
            }
            int[] t = PolygonMath.Triangulate(p);
            if (t != null)
                for (int i = 0; i < t.Length; i += 3) batch.Flat(top[t[i]], top[t[i + 2]], top[t[i + 1]]);
            for (int i = 0; i < n; i++)
            {
                int j = (i + 1) % n;
                Vector3 a = At(p, i, eaves), b = At(p, j, eaves);
                batch.Flat(a, top[i], top[j]);
                batch.Flat(a, top[j], b);
            }
        }

        static void Dome(MeshBatch batch, float[] outline, float eaves, float rise)
        {
            float[] p = Oriented(PolygonMath.Clean(outline));
            int n = p.Length / 2;
            Vector2 c = Centre(p);
            const int rings = 6;
            for (int k = 0; k < rings; k++)
            {
                float a0 = k * Mathf.PI / 2 / rings, a1 = (k + 1) * Mathf.PI / 2 / rings;
                for (int i = 0; i < n; i++)
                {
                    int j = (i + 1) % n;
                    Vector3 a = Shrunk(p, i, c, Mathf.Cos(a0), eaves + rise * Mathf.Sin(a0));
                    Vector3 b = Shrunk(p, j, c, Mathf.Cos(a0), eaves + rise * Mathf.Sin(a0));
                    Vector3 d = Shrunk(p, i, c, Mathf.Cos(a1), eaves + rise * Mathf.Sin(a1));
                    Vector3 e = Shrunk(p, j, c, Mathf.Cos(a1), eaves + rise * Mathf.Sin(a1));
                    batch.Flat(a, d, e);
                    batch.Flat(a, e, b);
                }
            }
        }

        static Vector3 Shrunk(float[] p, int i, Vector2 c, float scale, float y)
        {
            return new Vector3(c.x + (p[i * 2] - c.x) * scale, y, c.y + (p[i * 2 + 1] - c.y) * scale);
        }

        static Vector2 Centre(float[] outline)
        {
            float[] p = PolygonMath.Clean(outline);
            Vector2 sum = Vector2.zero;
            for (int i = 0; i < p.Length; i += 2) sum += new Vector2(p[i], p[i + 1]);
            return sum / (p.Length / 2);
        }

        Vector3 OnGround(float[] v, int i, float lift)
        {
            return new Vector3(v[i * 2], Terrain.Sample(v[i * 2], v[i * 2 + 1]) + lift, v[i * 2 + 1]);
        }

        static Vector3 At(float[] v, int i, float y) { return new Vector3(v[i * 2], y, v[i * 2 + 1]); }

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
