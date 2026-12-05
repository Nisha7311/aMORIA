using System.Collections.Generic;
using DuoVerse.Core;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>Coconut palms and broad-leaved trees scattered on open ground. Their
    /// positions are artist-created, not mapped; they avoid mapped buildings, roads and
    /// water.</summary>
    [RequireComponent(typeof(WorldBuilder))]
    public class Vegetation : MonoBehaviour
    {
        public Material trunk, leaf, canopy;
        public float radius = 560f, spacing = 12f;
        public int seed = 1010;

        public void Build()
        {
            WorldBuilder world = GetComponent<WorldBuilder>();
            GeoPilot pilot = world.Pilot;
            var random = new System.Random(seed);
            var set = new ChunkSet(120f);
            for (float gx = -radius; gx <= radius; gx += spacing)
                for (float gz = -radius; gz <= radius; gz += spacing)
                {
                    float x = gx + (float)random.NextDouble() * spacing * 0.8f;
                    float z = gz + (float)random.NextDouble() * spacing * 0.8f;
                    bool grow = random.NextDouble() < 0.36;
                    if (!grow || x * x + z * z > radius * radius || !Open(pilot, x, z)) continue;
                    Vector3 foot = new Vector3(x, world.Terrain.Sample(x, z), z);
                    if (random.NextDouble() < 0.6) Palm(set.At(x, z, trunk), set.At(x, z, leaf), foot, random);
                    else Broadleaf(set.At(x, z, trunk), set.At(x, z, canopy), foot, random);
                }
            set.Build(transform, trunk);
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
            {
                if (a.kind == "water" && (PolygonMath.Contains(a.p, x, z) || PolygonMath.DistanceToLine(a.p, x, z) < 4f)) return false;
                if ((a.kind == "place_of_worship" || a.kind == "leisure:pitch") && Near(a.p, x, z, 3f)) return false;
            }
            return true;
        }

        static bool Near(float[] outline, float x, float z, float margin)
        {
            if (Mathf.Abs(outline[0] - x) > 250f || Mathf.Abs(outline[1] - z) > 250f) return false;
            return PolygonMath.Contains(outline, x, z) || PolygonMath.DistanceToLine(outline, x, z) < margin;
        }

        static void Stem(MeshBatch wood, Vector3 foot, float height, Vector3 bend, float thick, float thin)
        {
            const int segments = 5, sides = 6;
            for (int s = 0; s < segments; s++)
            {
                float u0 = (float)s / segments, u1 = (s + 1f) / segments;
                Vector3 c0 = foot + Vector3.up * (height * u0) + bend * (u0 * u0), c1 = foot + Vector3.up * (height * u1) + bend * (u1 * u1);
                float r0 = Mathf.Lerp(thick, thin, u0), r1 = Mathf.Lerp(thick, thin, u1);
                for (int i = 0; i < sides; i++)
                {
                    float a = i * Mathf.PI * 2 / sides, b = (i + 1) * Mathf.PI * 2 / sides;
                    Vector3 da = new Vector3(Mathf.Cos(a), 0, Mathf.Sin(a)), db = new Vector3(Mathf.Cos(b), 0, Mathf.Sin(b));
                    wood.Flat(c0 + da * r0, c1 + da * r1, c1 + db * r1);
                    wood.Flat(c0 + da * r0, c1 + db * r1, c0 + db * r0);
                }
            }
        }

        /// <summary>Neem-like crown made of many small leaf blades.</summary>
        static void Broadleaf(MeshBatch wood, MeshBatch leaves, Vector3 foot, System.Random random)
        {
            float height = 2.6f + (float)random.NextDouble() * 1.6f;
            Stem(wood, foot, height, Vector3.zero, 0.24f, 0.17f);
            Vector3 top = foot + Vector3.up * height;
            for (int clump = 0; clump < 7; clump++)
            {
                Vector3 centre = top + new Vector3(Range(random, -1.8f, 1.8f), Range(random, 0.5f, 2.6f), Range(random, -1.8f, 1.8f));
                Stem(wood, top - Vector3.up * 0.3f, 0.1f, centre - top + Vector3.up * 0.2f, 0.09f, 0.03f);
                for (int blade = 0; blade < 30; blade++)
                {
                    Vector3 dir = new Vector3(Range(random, -1, 1), Range(random, -0.8f, 1), Range(random, -1, 1)).normalized;
                    Vector3 at = centre + dir * Range(random, 0.55f, 1.15f);
                    Vector3 side = Vector3.Cross(dir, Vector3.up).normalized * 0.17f, tip = Vector3.Cross(side, dir).normalized * 0.36f;
                    leaves.Flat(at - tip, at + side, at + tip); leaves.Flat(at - tip, at + tip, at - side);
                    leaves.Flat(at - tip, at + tip, at + side); leaves.Flat(at - tip, at - side, at + tip);
                }
            }
        }

        static float Range(System.Random random, float a, float b) { return a + (float)random.NextDouble() * (b - a); }

        static void Palm(MeshBatch wood, MeshBatch leaves, Vector3 foot, System.Random random)
        {
            float height = Range(random, 6f, 10.5f);
            float heading = Range(random, 0, 360);
            Vector3 bend = Quaternion.Euler(0, heading, 0) * Vector3.forward * Range(random, 0.4f, 1.5f);
            Stem(wood, foot, height, bend, 0.22f, 0.12f);
            Vector3 crown = foot + Vector3.up * height + bend;
            for (int f = 0; f < 11; f++)
            {
                Quaternion turn = Quaternion.Euler(0, heading + f * 33f + Range(random, 0, 20), 0);
                Vector3 outward = turn * Vector3.forward, across = turn * Vector3.right;
                float length = Range(random, 2.7f, 3.8f);
                float lift = f % 3 == 0 ? 1.5f : f % 3 == 1 ? 0.9f : 0.35f;
                Vector3 previous = crown;
                const int pieces = 6;
                for (int s = 1; s <= pieces; s++)
                {
                    float u = (float)s / pieces;
                    Vector3 next = crown + outward * (length * u) + Vector3.up * (lift * Mathf.Sin(u * Mathf.PI * 0.8f) - 1.2f * u * u);
                    float width = Mathf.Sin(Mathf.Min(u, 0.93f) * Mathf.PI) * 0.7f + 0.06f;
                    // Separate leaflets on each side of the rib.
                    for (int side = -1; side <= 1; side += 2)
                    {
                        Vector3 tip = Vector3.Lerp(previous, next, 1.1f) + across * (width * side) - Vector3.up * (width * 0.35f);
                        Vector3 near = Vector3.Lerp(previous, next, 0.7f);
                        leaves.Flat(previous, tip, near); leaves.Flat(previous, near, tip);
                    }
                    previous = next;
                }
            }
        }
    }
}
