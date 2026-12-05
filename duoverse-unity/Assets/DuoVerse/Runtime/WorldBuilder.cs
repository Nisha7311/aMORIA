using System.Collections.Generic;
using DuoVerse.Core;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>Builds ground, roads, water and building massing from the pilot data.
    /// Geometry is batched in square chunks so off-screen blocks can be culled.</summary>
    public class WorldBuilder : MonoBehaviour
    {
        public TextAsset data;
        public Material ground, road, wall, roof, water, landmarkStone;
        public float chunkSize = 120f;

        public GeoPilot Pilot { get; private set; }

        public void Build()
        {
            Pilot = JsonUtility.FromJson<GeoPilot>(data.text);
            BuildGround();
            BuildFlatLayers();
            BuildBuildings();
            BuildLandmarkParts();
        }

        void BuildGround()
        {
            const float s = 900f;
            MeshBatch b = new MeshBatch();
            b.Flat(new Vector3(-s, 0, -s), new Vector3(-s, 0, s), new Vector3(s, 0, s));
            b.Flat(new Vector3(-s, 0, -s), new Vector3(s, 0, s), new Vector3(s, 0, -s));
            b.Build("Ground", transform, ground, true);
        }

        void BuildFlatLayers()
        {
            MeshBatch roads = new MeshBatch(), waters = new MeshBatch();
            int layer = 0;
            foreach (GeoRoad r in Pilot.roads)
            {
                float[] v = RoadRibbon.Vertices(r.p, r.width);
                if (v == null) continue;
                // Tiny per-road offset avoids flicker where roads overlap.
                float y = 0.02f + (layer++ % 8) * 0.001f;
                int[] t = RoadRibbon.Triangles(r.p.Length / 2);
                for (int i = 0; i < t.Length; i += 3)
                    roads.Flat(At(v, t[i], y), At(v, t[i + 1], y), At(v, t[i + 2], y));
            }
            foreach (GeoArea a in Pilot.areas)
                if (a.kind == "water") Cap(waters, a.p, 0.01f);
            roads.Build("Roads", transform, road, false);
            waters.Build("Water", transform, water, false);
        }

        void BuildBuildings()
        {
            Dictionary<Vector2Int, MeshBatch[]> chunks = new Dictionary<Vector2Int, MeshBatch[]>();
            foreach (GeoBuilding b in Pilot.buildings)
            {
                if (b.replaced_by_parts) continue;
                Vector2Int key = new Vector2Int(Mathf.FloorToInt(b.p[0] / chunkSize), Mathf.FloorToInt(b.p[1] / chunkSize));
                MeshBatch[] pair;
                if (!chunks.TryGetValue(key, out pair)) chunks[key] = pair = new[] { new MeshBatch(), new MeshBatch() };
                Walls(pair[0], b.p, 0, b.height);
                Cap(pair[1], b.p, b.height);
            }
            foreach (KeyValuePair<Vector2Int, MeshBatch[]> c in chunks)
            {
                c.Value[0].Build("Walls " + c.Key, transform, wall, true);
                c.Value[1].Build("Roofs " + c.Key, transform, roof, false);
            }
        }

        /// <summary>Temple massing from mapped parts. Roof shapes are approximated by a
        /// cone to the outline's centre; no carving or sculpture is represented.</summary>
        void BuildLandmarkParts()
        {
            MeshBatch stone = new MeshBatch();
            foreach (GeoPart part in Pilot.parts)
            {
                float eaves = part.height - part.roof_height;
                Walls(stone, part.p, part.min_height, eaves);
                if (part.roof_height <= 0.01f) { Cap(stone, part.p, part.height); continue; }
                float[] p = Oriented(part.p);
                int n = p.Length / 2;
                Vector3 apex = Vector3.zero;
                for (int i = 0; i < n; i++) apex += new Vector3(p[i * 2], 0, p[i * 2 + 1]);
                apex /= n;
                apex.y = part.height;
                for (int i = 0; i < n; i++)
                {
                    int j = (i + 1) % n;
                    stone.Flat(At(p, i, eaves), apex, At(p, j, eaves));
                }
            }
            stone.Build("Brihadeeswarar massing (approximate)", transform, landmarkStone, true);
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

        static void Walls(MeshBatch batch, float[] outline, float bottom, float top)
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
