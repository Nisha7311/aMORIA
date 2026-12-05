using System.Collections.Generic;
using DuoVerse.Core;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>Coconut palms scattered on open ground. Their positions are
    /// artist-created, not mapped; they avoid mapped buildings, roads and water.</summary>
    [RequireComponent(typeof(WorldBuilder))]
    public class Vegetation : MonoBehaviour
    {
        public Material trunk, leaf;
        public float radius = 560f, spacing = 13f;
        public int seed = 1010;

        public void Build()
        {
            WorldBuilder world = GetComponent<WorldBuilder>();
            GeoPilot pilot = world.Pilot;
            var random = new System.Random(seed);
            var chunks = new Dictionary<Vector2Int, MeshBatch[]>();
            for (float gx = -radius; gx <= radius; gx += spacing)
                for (float gz = -radius; gz <= radius; gz += spacing)
                {
                    float x = gx + (float)random.NextDouble() * spacing * 0.8f;
                    float z = gz + (float)random.NextDouble() * spacing * 0.8f;
                    bool grow = random.NextDouble() < 0.4;
                    if (!grow || x * x + z * z > radius * radius || !Open(pilot, x, z)) continue;
                    var key = new Vector2Int(Mathf.FloorToInt(x / 120f), Mathf.FloorToInt(z / 120f));
                    MeshBatch[] pair;
                    if (!chunks.TryGetValue(key, out pair)) chunks[key] = pair = new[] { new MeshBatch(), new MeshBatch() };
                    Palm(pair[0], pair[1], new Vector3(x, world.Terrain.Sample(x, z), z), random);
                }
            foreach (var c in chunks)
            {
                c.Value[0].Build("Palm trunks " + c.Key, transform, trunk, true);
                c.Value[1].Build("Palm leaves " + c.Key, transform, leaf, false);
            }
        }

        static bool Open(GeoPilot pilot, float x, float z)
        {
            float dx = x - pilot.spawn_x, dz = z - pilot.spawn_z;
            if (dx * dx + dz * dz < 64f) return false;
            foreach (GeoRoad r in pilot.roads)
                if (PolygonMath.DistanceToLine(r.p, x, z) < r.width / 2 + 2.5f) return false;
            foreach (GeoBuilding b in pilot.buildings)
                if (Near(b.p, x, z, 3f)) return false;
            foreach (GeoPart p in pilot.parts)
                if (Near(p.p, x, z, 12f)) return false;
            foreach (GeoArea a in pilot.areas)
                if ((a.kind == "water" || a.kind == "place_of_worship" || a.kind == "leisure:pitch") && Near(a.p, x, z, 3f)) return false;
            return true;
        }

        static bool Near(float[] outline, float x, float z, float margin)
        {
            if (Mathf.Abs(outline[0] - x) > 250f || Mathf.Abs(outline[1] - z) > 250f) return false;
            return PolygonMath.Contains(outline, x, z) || PolygonMath.DistanceToLine(outline, x, z) < margin;
        }

        static void Palm(MeshBatch wood, MeshBatch leaves, Vector3 foot, System.Random random)
        {
            float height = 6f + (float)random.NextDouble() * 4.5f;
            float heading = (float)random.NextDouble() * 360f;
            Vector3 bend = Quaternion.Euler(0, heading, 0) * Vector3.forward * (0.4f + (float)random.NextDouble() * 1.1f);
            const int segments = 5, sides = 6;
            for (int s = 0; s < segments; s++)
            {
                float u0 = (float)s / segments, u1 = (s + 1f) / segments;
                Vector3 c0 = foot + Vector3.up * (height * u0) + bend * (u0 * u0), c1 = foot + Vector3.up * (height * u1) + bend * (u1 * u1);
                float r0 = Mathf.Lerp(0.2f, 0.12f, u0), r1 = Mathf.Lerp(0.2f, 0.12f, u1);
                for (int i = 0; i < sides; i++)
                {
                    float a = i * Mathf.PI * 2 / sides, b = (i + 1) * Mathf.PI * 2 / sides;
                    Vector3 da = new Vector3(Mathf.Cos(a), 0, Mathf.Sin(a)), db = new Vector3(Mathf.Cos(b), 0, Mathf.Sin(b));
                    wood.Flat(c0 + da * r0, c1 + da * r1, c1 + db * r1);
                    wood.Flat(c0 + da * r0, c1 + db * r1, c0 + db * r0);
                }
            }
            Vector3 crown = foot + Vector3.up * height + bend;
            for (int f = 0; f < 10; f++)
            {
                Quaternion turn = Quaternion.Euler(0, heading + f * 36f + (float)random.NextDouble() * 20f, 0);
                Vector3 outward = turn * Vector3.forward, across = turn * Vector3.right;
                float length = 2.6f + (float)random.NextDouble();
                float lift = f % 2 == 0 ? 1.1f : 0.45f;
                Vector3 previous = crown;
                float previousWidth = 0.08f;
                for (int s = 1; s <= 4; s++)
                {
                    float u = s / 4f;
                    Vector3 next = crown + outward * (length * u) + Vector3.up * (lift * Mathf.Sin(u * Mathf.PI * 0.8f) - 1.1f * u * u);
                    float width = Mathf.Sin(Mathf.Min(u, 0.92f) * Mathf.PI) * 0.45f + 0.03f;
                    Vector3 a = previous - across * previousWidth, b = previous + across * previousWidth;
                    Vector3 c = next + across * width, d = next - across * width;
                    // Both sides, so fronds are visible from below.
                    leaves.Flat(a, d, c); leaves.Flat(a, c, b);
                    leaves.Flat(a, c, d); leaves.Flat(a, b, c);
                    previous = next; previousWidth = width;
                }
            }
        }
    }
}
