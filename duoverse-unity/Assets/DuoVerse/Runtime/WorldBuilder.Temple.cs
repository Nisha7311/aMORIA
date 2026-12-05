using DuoVerse.Core;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>The temple. Outlines and heights come from mapped building parts; the
    /// tiered tower, pilasters, cornices, niches and finials are an artist-created
    /// approximation, not a survey of the monument.</summary>
    public partial class WorldBuilder
    {
        void BuildTemple()
        {
            if (Pilot.parts == null || Pilot.parts.Length == 0) return;
            GeoPart summit = Pilot.parts[0];
            foreach (GeoPart p in Pilot.parts) if (p.height > summit.height) summit = p;
            Vector2 tower = Centre(summit.p);
            float floor = Terrain.Sample(tower.x, tower.y);
            ChunkSet set = new ChunkSet(400f);

            // The four long sloping parts are the faces of the main tower's pyramid.
            float reach = 0, yaw = 0;
            foreach (GeoPart part in Pilot.parts)
            {
                if (!IsTowerFace(part)) continue;
                for (int i = 0; i + 1 < part.p.Length; i += 2)
                {
                    Vector2 d = new Vector2(part.p[i], part.p[i + 1]) - tower;
                    if (d.magnitude <= reach) continue;
                    reach = d.magnitude;
                    yaw = -Mathf.Repeat(Mathf.Atan2(d.y, d.x) * Mathf.Rad2Deg - 45f, 90f);
                }
            }
            if (reach > 5f) Tower(set, new Vector3(tower.x, floor, tower.y), reach / Mathf.Sqrt(2f), yaw);

            foreach (GeoPart part in Pilot.parts)
            {
                if (reach > 5f && (IsTowerFace(part) || part == summit || (part.height >= 59f && part.min_height < 1f))) continue;
                float eaves = floor + part.height - part.roof_height;
                float bottom = floor + part.min_height - (part.min_height <= 0 ? 0.6f : 0f);
                float[] p = Oriented(PolygonMath.Clean(part.p));
                Vector2 c = Centre(p);
                MeshBatch stone = set.At(c.x, c.y, landmarkStone);
                Walls(stone, p, bottom, eaves);
                StoneTrim(set, p, Mathf.Max(bottom, floor + part.min_height), eaves);
                if (part.roof_height <= 0.01f) { Cap(stone, p, eaves); continue; }
                if (part.roof_shape == "skillion") Skillion(stone, p, eaves, part.roof_height, tower);
                else
                {
                    Dome(stone, p, eaves, part.roof_height);
                    set.At(c.x, c.y, gold).Lathe(new Vector3(c.x, eaves + part.roof_height - 0.1f, c.y), 8, 0,
                        new Vector2(0.28f, 0), new Vector2(0.34f, 0.3f), new Vector2(0.12f, 0.45f), new Vector2(0.2f, 0.65f), new Vector2(0.01f, 1.1f));
                }
            }
            set.Build(transform, landmarkStone);
        }

        static bool IsTowerFace(GeoPart p) { return p.roof_shape == "skillion" && p.roof_height >= 30f; }

        /// <summary>Plinth moulding, cornices, pilasters and a crest around an outline.</summary>
        void StoneTrim(ChunkSet set, float[] p, float bottom, float top)
        {
            float height = top - bottom;
            if (height < 2f) return;
            int n = p.Length / 2;
            for (int i = 0; i < n; i++)
            {
                Vector3 a = At(p, i, 0), along = At(p, (i + 1) % n, 0) - a;
                float len = along.magnitude;
                if (len < 1.2f) continue;
                along /= len;
                Vector3 outward = new Vector3(along.z, 0, -along.x);
                float turn = Mathf.Atan2(-along.z, along.x) * Mathf.Rad2Deg;
                Vector3 mid = a + along * (len / 2);
                MeshBatch stone = set.At(a.x, a.z, landmarkStone);
                stone.Box(mid + outward * 0.18f + Vector3.up * (bottom + 0.35f), new Vector3(len / 2 + 0.18f, 0.35f, 0.18f), turn);
                stone.Box(mid + outward * 0.28f + Vector3.up * (top - 0.18f), new Vector3(len / 2 + 0.28f, 0.18f, 0.28f), turn);
                int count = Mathf.FloorToInt(len / 2.4f);
                for (int k = 0; k <= count && height > 3.5f; k++)
                {
                    float s = count == 0 ? len / 2 : 0.35f + (len - 0.7f) * k / count;
                    stone.Box(a + along * s + outward * 0.1f + Vector3.up * (bottom + height / 2), new Vector3(0.18f, height / 2 - 0.35f, 0.1f), turn);
                }
                int crest = Mathf.FloorToInt(len / 1.7f);
                for (int k = 0; k < crest; k++)
                {
                    Vector3 at = a + along * ((k + 0.5f) * len / crest) + Vector3.up * (top + 0.22f);
                    stone.Box(at, new Vector3(0.32f, 0.22f, 0.24f), turn);
                    stone.Box(at + Vector3.up * 0.34f, new Vector3(0.18f, 0.12f, 0.16f), turn);
                }
            }
        }

        void Tower(ChunkSet set, Vector3 foot, float half, float yaw)
        {
            MeshBatch stone = set.At(foot.x, foot.z, landmarkStone), shade = set.At(foot.x, foot.z, niche), brass = set.At(foot.x, foot.z, gold);
            System.Action<MeshBatch, float, float, float> block = (b, h, y0, y1) =>
                b.Box(foot + Vector3.up * ((y0 + y1) / 2), new Vector3(h, (y1 - y0) / 2, h), yaw);

            // Plinth mouldings, two tall storeys and their cornices.
            block(stone, half + 1.1f, -0.6f, 0.9f);
            block(stone, half + 0.7f, 0.9f, 1.7f);
            block(stone, half, 1.7f, 19.4f);
            block(stone, half + 0.75f, 9.3f, 10.1f);
            block(stone, half + 0.35f, 10.1f, 10.6f);
            block(stone, half + 1.0f, 19.2f, 20f);
            for (int face = 0; face < 4; face++)
            {
                float faceYaw = yaw + face * 90f;
                Quaternion q = Quaternion.Euler(0, faceYaw, 0);
                for (int level = 0; level < 2; level++)
                {
                    float y0 = level == 0 ? 1.7f : 10.6f, y1 = level == 0 ? 9.3f : 19.2f;
                    for (int k = -4; k <= 4; k++)
                    {
                        stone.Box(foot + q * new Vector3(k * (half - 0.4f) / 4f, (y0 + y1) / 2, half + 0.14f), new Vector3(0.24f, (y1 - y0) / 2, 0.18f), faceYaw);
                        if (k == 4 || (k & 1) != 0) continue;
                        float x = (k + 0.5f) * (half - 0.4f) / 4f;
                        shade.Box(foot + q * new Vector3(x, y0 + 2.1f, half + 0.03f), new Vector3(0.7f, 1.35f, 0.05f), faceYaw);
                        stone.Box(foot + q * new Vector3(x, y0 + 1.75f, half + 0.12f), new Vector3(0.28f, 0.85f, 0.12f), faceYaw);
                        stone.Box(foot + q * new Vector3(x, y0 + 2.8f, half + 0.14f), new Vector3(0.2f, 0.22f, 0.14f), faceYaw);
                        stone.Box(foot + q * new Vector3(x, y0 + 3.65f, half + 0.3f), new Vector3(1.0f, 0.16f, 0.3f), faceYaw);
                        stone.Box(foot + q * new Vector3(x, y0 + 4.05f, half + 0.22f), new Vector3(0.6f, 0.24f, 0.22f), faceYaw);
                    }
                }
            }

            // Thirteen diminishing tiers, each with a cornice and a row of miniature shrines.
            const int tiers = 13;
            const float start = 20f, rise = 37f / tiers;
            for (int i = 0; i < tiers; i++)
            {
                float w = Mathf.Lerp(half - 0.5f, 4.3f, i / (tiers - 1f));
                float y = start + i * rise;
                block(stone, w - 0.55f, y, y + rise * 0.66f);
                block(stone, w + 0.12f, y + rise * 0.66f, y + rise * 0.78f);
                int count = Mathf.Max(3, Mathf.RoundToInt(2 * w / 2.1f));
                for (int face = 0; face < 4; face++)
                {
                    float faceYaw = yaw + face * 90f;
                    Quaternion q = Quaternion.Euler(0, faceYaw, 0);
                    stone.Box(foot + q * new Vector3(0, y + rise * 0.36f, w - 0.4f), new Vector3(w * 0.2f, rise * 0.36f, 0.32f), faceYaw);
                    shade.Box(foot + q * new Vector3(0, y + rise * 0.3f, w - 0.06f), new Vector3(w * 0.07f, rise * 0.24f, 0.04f), faceYaw);
                    for (int k = 0; k < count; k++)
                    {
                        float x = Mathf.Lerp(-w + 0.5f, w - 0.5f, k / (count - 1f));
                        bool big = k == 0 || k == count / 2;
                        float tall = big ? 0.36f : 0.26f, wide = big ? 0.52f : 0.36f;
                        Vector3 at = foot + q * new Vector3(x, y + rise * 0.78f + tall, w - 0.28f);
                        stone.Box(at, new Vector3(wide, tall, 0.3f), faceYaw);
                        stone.Lathe(at + Vector3.up * tall, 6, faceYaw, new Vector2(wide * 0.85f, 0), new Vector2(wide * 0.7f, 0.2f), new Vector2(0.03f, 0.42f));
                        stone.Box(foot + q * new Vector3(x, y + rise * 0.33f, w - 0.5f), new Vector3(0.12f, rise * 0.32f, 0.12f), faceYaw);
                    }
                }
            }

            // Neck, domed capstone and gilt finial, reaching the mapped 66 m.
            stone.Lathe(foot, 8, yaw + 22.5f, new Vector2(4.4f, 57f), new Vector2(3.4f, 57.4f), new Vector2(3.2f, 59.8f), new Vector2(4.7f, 60.2f),
                new Vector2(4.95f, 61.2f), new Vector2(4.45f, 62.5f), new Vector2(3.2f, 63.5f), new Vector2(1.5f, 64.1f), new Vector2(0.8f, 64.3f));
            brass.Lathe(foot, 12, 0, new Vector2(0.85f, 64.25f), new Vector2(1.05f, 64.65f), new Vector2(0.45f, 65f),
                new Vector2(0.68f, 65.45f), new Vector2(0.22f, 65.9f), new Vector2(0.3f, 66.1f), new Vector2(0.02f, 66.8f));
            for (int corner = 0; corner < 4; corner++)
            {
                Vector3 at = foot + Quaternion.Euler(0, yaw + 45f + corner * 90f, 0) * new Vector3(0, 57.55f, 5f);
                stone.Box(at, new Vector3(0.42f, 0.4f, 0.75f), yaw + 45f + corner * 90f);
                stone.Box(at + Vector3.up * 0.62f, new Vector3(0.25f, 0.28f, 0.28f), yaw + 45f + corner * 90f);
            }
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

        static void Dome(MeshBatch batch, float[] p, float eaves, float rise)
        {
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
    }
}
