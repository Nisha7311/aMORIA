using System.Collections.Generic;
using DuoVerse.Core.Racing;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>Race venues built in code: a neon city circuit, a drag strip and a dirt
    /// loop. These are invented tracks, not places on the map.</summary>
    public class Track : MonoBehaviour
    {
        public readonly List<Vector3> path = new List<Vector3>();
        public bool loop, dirt;
        public float width = 16f;
        public float Length { get; private set; }

        public void Build(Mode mode, int round)
        {
            dirt = mode == Mode.OffRoad;
            loop = mode != Mode.Drag && mode != Mode.Street && mode != Mode.TimeTrial && mode != Mode.Traffic;
            width = mode == Mode.Drag ? 18f : mode == Mode.Drift ? 22f : dirt ? 13f : 16f;
            if (mode == Mode.Drag)
                for (int i = 0; i <= 110; i++) path.Add(new Vector3(0, 0, i * 6f));
            else Curve((int)mode * 31 + round * 7 + 5, mode == Mode.Drift ? 95f : dirt ? 130f : 190f, mode == Mode.Drift ? 0.2f : 0.34f);
            for (int i = 1; i < path.Count; i++) Length += Vector3.Distance(path[i - 1], path[i]);
            Surface();
            Scenery((int)mode * 13 + round);
        }

        /// <summary>A closed or open course around a wobbling ring, smooth enough to drive.</summary>
        void Curve(int seed, float radius, float wobble)
        {
            var random = new System.Random(seed);
            const int controls = 11;
            var p = new Vector3[controls];
            for (int i = 0; i < controls; i++)
            {
                float a = i * Mathf.PI * 2 / controls;
                float r = radius * (1 + ((float)random.NextDouble() * 2 - 1) * wobble);
                p[i] = new Vector3(Mathf.Cos(a) * r * 1.25f, 0, Mathf.Sin(a) * r);
            }
            int segments = loop ? controls : controls - 3;
            for (int s = 0; s < segments; s++)
                for (int k = 0; k < 14; k++)
                {
                    float t = k / 14f;
                    Vector3 a = p[(s + controls - 1) % controls], b = p[s % controls], c = p[(s + 1) % controls], d = p[(s + 2) % controls];
                    path.Add(0.5f * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t));
                }
        }

        public Vector3 Point(int i) { int n = path.Count; return path[loop ? ((i % n) + n) % n : Mathf.Clamp(i, 0, n - 1)]; }

        public Vector3 Direction(int i)
        {
            Vector3 d = Point(i + 1) - Point(i - 1);
            return d.sqrMagnitude < 0.001f ? Vector3.forward : d.normalized;
        }

        public int Nearest(Vector3 at, int near)
        {
            int best = near;
            float d = float.MaxValue;
            for (int k = -8; k <= 20; k++)
            {
                float q = (Point(near + k) - at).sqrMagnitude;
                if (q < d) { d = q; best = near + k; }
            }
            int n = path.Count;
            return loop ? ((best % n) + n) % n : Mathf.Clamp(best, 0, n - 1);
        }

        /// <summary>Checkpoints in order, ending at the finish line.</summary>
        public float[] Checkpoints(int first)
        {
            var r = new List<float>();
            int end = loop ? first + path.Count : path.Count - 3;
            for (int i = first + 7; i < end; i += 7) { r.Add(Point(i).x); r.Add(Point(i).z); }
            Vector3 finish = Point(end);
            r.Add(finish.x); r.Add(finish.z);
            return r.ToArray();
        }

        void Surface()
        {
            Kit kit = Kit.Get;
            var road = new MeshBatch();
            var shoulder = new MeshBatch();
            var barrier = new MeshBatch();
            var blue = new MeshBatch();
            var pink = new MeshBatch();
            var paint = new MeshBatch();
            int n = loop ? path.Count : path.Count - 1;
            for (int i = 0; i < n; i++)
            {
                Vector3 a = Point(i), b = Point(i + 1);
                Vector3 ra = Vector3.Cross(Vector3.up, Direction(i)), rb = Vector3.Cross(Vector3.up, Direction(i + 1));
                System.Action<MeshBatch, float, float, float> strip = (m, from, to, y) =>
                    m.Quad(a + ra * from + Vector3.up * y, b + rb * from + Vector3.up * y, b + rb * to + Vector3.up * y, a + ra * to + Vector3.up * y);
                strip(road, -width / 2, width / 2, 0.03f);
                strip(shoulder, -width / 2 - 2.5f, -width / 2, 0.02f);
                strip(shoulder, width / 2, width / 2 + 2.5f, 0.02f);
                if (!dirt)
                {
                    strip(paint, -width / 2 + 0.25f, -width / 2 + 0.45f, 0.045f);
                    strip(paint, width / 2 - 0.45f, width / 2 - 0.25f, 0.045f);
                    if (i % 2 == 0) strip(paint, -0.1f, 0.1f, 0.045f);
                }
                for (int side = -1; side <= 1; side += 2)
                {
                    Vector3 p = a + ra * side * (width / 2 + 2.6f), q = b + rb * side * (width / 2 + 2.6f), d = q - p;
                    float turn = Mathf.Atan2(-d.z, d.x) * Mathf.Rad2Deg;
                    barrier.Box((p + q) / 2 + Vector3.up * 0.5f, new Vector3(d.magnitude / 2 + 0.15f, 0.5f, 0.22f), turn);
                    if (!dirt) (side < 0 ? blue : pink).Box((p + q) / 2 + Vector3.up * 1.04f, new Vector3(d.magnitude / 2 + 0.1f, 0.05f, 0.1f), turn);
                }
            }
            road.Build("Road", transform, dirt ? Kit.Tinted(kit.ground, new Color(0.55f, 0.4f, 0.27f)) : kit.road, true);
            shoulder.Build("Shoulder", transform, dirt ? Kit.Tinted(kit.ground, new Color(0.45f, 0.38f, 0.25f)) : kit.concrete, true);
            barrier.Build("Barriers", transform, dirt ? Kit.Solid(new Color(0.3f, 0.18f, 0.09f), 0.1f) : Kit.Solid(new Color(0.12f, 0.13f, 0.2f), 0.55f, 0.5f), true);
            blue.Build("Blue neon", transform, Kit.Neon(new Color(0.15f, 0.7f, 1f), 3f), false);
            pink.Build("Pink neon", transform, Kit.Neon(new Color(1f, 0.15f, 0.7f), 3f), false);
            paint.Build("Lines", transform, Kit.Solid(new Color(0.85f, 0.87f, 0.95f), 0.3f), false);

            var land = new MeshBatch();
            const float e = 520f;
            land.Quad(new Vector3(-e, -0.02f, -e), new Vector3(-e, -0.02f, e + 300), new Vector3(e, -0.02f, e + 300), new Vector3(e, -0.02f, -e));
            land.Build("Land", transform, dirt ? kit.ground : Kit.Tinted(kit.concrete, new Color(0.1f, 0.11f, 0.17f)), true);
            Gate(loop ? 0 : path.Count - 3, "FINISH");
            if (!loop) Gate(6, "START");
        }

        void Gate(int at, string words)
        {
            Vector3 c = Point(at), forward = Direction(at), right = Vector3.Cross(Vector3.up, forward);
            Quaternion q = Quaternion.LookRotation(forward);
            Material post = Kit.Solid(new Color(0.1f, 0.1f, 0.15f), 0.6f, 0.7f);
            for (int side = -1; side <= 1; side += 2)
                ProcMesh.Rod("Post", transform, c + right * side * (width / 2 + 1.5f), c + right * side * (width / 2 + 1.5f) + Vector3.up * 6.5f, 0.3f, post);
            ProcMesh.Part("Beam", transform, ProcMesh.Box(new Vector3(width + 3f, 1.4f, 0.4f)), post, c + Vector3.up * 6.4f, q);
            ProcMesh.Part("Glow", transform, ProcMesh.Box(new Vector3(width + 3f, 0.12f, 0.46f)), Kit.Neon(new Color(1f, 0.2f, 0.75f), 4f), c + Vector3.up * 5.65f, q);
            VehicleFactory.Label(transform, words, c + Vector3.up * 6.45f - forward * 0.26f, 0.16f, Color.white, q);
        }

        void Scenery(int seed)
        {
            var random = new System.Random(seed + 400);
            var set = new ChunkSet(110f);
            Material[] walls = { Kit.Solid(new Color(0.1f, 0.12f, 0.22f), 0.7f, 0.5f), Kit.Solid(new Color(0.16f, 0.12f, 0.26f), 0.6f, 0.4f) };
            Material[] lights = { Kit.Neon(new Color(0.2f, 0.75f, 1f), 1.7f), Kit.Neon(new Color(1f, 0.25f, 0.75f), 1.7f), Kit.Neon(new Color(1f, 0.75f, 0.4f), 1.4f) };
            Material rock = Kit.Get.stone, wood = Kit.Solid(new Color(0.24f, 0.17f, 0.1f), 0.1f), green = Kit.Solid(new Color(0.12f, 0.3f, 0.13f), 0.15f);
            for (int i = 0; i < path.Count; i += 3)
                for (int side = -1; side <= 1; side += 2)
                {
                    Vector3 right = Vector3.Cross(Vector3.up, Direction(i));
                    float away = width / 2 + 9f + (float)random.NextDouble() * (dirt ? 30f : 22f);
                    Vector3 at = Point(i) + right * side * away;
                    if (!Clear(at, width / 2 + 7f)) continue;
                    if (dirt)
                    {
                        if (random.Next(3) == 0) set.At(at.x, at.z, rock).Lathe(at, 6, random.Next(60), new Vector2(1f + random.Next(3), 0), new Vector2(0.8f, 1.2f + random.Next(2)), new Vector2(0.05f, 2f + random.Next(2)));
                        else
                        {
                            set.At(at.x, at.z, wood).Box(at + Vector3.up * 1.2f, new Vector3(0.18f, 1.2f, 0.18f), 0);
                            set.At(at.x, at.z, green).Lathe(at + Vector3.up * 1.8f, 7, random.Next(60), new Vector2(1.9f, 0), new Vector2(1.1f, 1.6f), new Vector2(0.05f, 3.6f));
                        }
                        continue;
                    }
                    float h = 6f + Mathf.Pow((float)random.NextDouble(), 2f) * 34f, w = 2.5f + (float)random.NextDouble() * 2.5f;
                    float turn = random.Next(90);
                    if (!Clear(at, width / 2 + 3f + w * 1.5f)) continue;
                    set.At(at.x, at.z, walls[random.Next(2)]).Box(at + Vector3.up * h / 2, new Vector3(w, h / 2, w), turn);
                    Material glow = lights[random.Next(3)];
                    for (float y = 2f; y < h - 0.6f; y += 2.2f)
                        if (random.Next(3) > 0) set.At(at.x, at.z, glow).Box(at + Vector3.up * y, new Vector3(w * (0.35f + 0.65f * (float)random.NextDouble()), 0.14f, w + 0.04f), turn);
                }
            if (!dirt)
                for (int i = 0; i < path.Count; i += 6)
                {
                    Vector3 right = Vector3.Cross(Vector3.up, Direction(i));
                    int side = (i / 6) % 2 == 0 ? 1 : -1;
                    Vector3 foot = Point(i) + right * side * (width / 2 + 3.6f);
                    set.At(foot.x, foot.z, walls[0]).Box(foot + Vector3.up * 3.5f, new Vector3(0.12f, 3.5f, 0.12f), 0);
                    set.At(foot.x, foot.z, lights[(i / 6) % 3]).Box(foot + Vector3.up * 7f - right * side * 0.8f, new Vector3(0.7f, 0.14f, 0.7f), 0);
                }
            set.Build(transform);
        }

        bool Clear(Vector3 at, float margin)
        {
            for (int i = 0; i < path.Count; i += 2) if ((path[i] - at).sqrMagnitude < margin * margin) return false;
            return true;
        }
    }
}
