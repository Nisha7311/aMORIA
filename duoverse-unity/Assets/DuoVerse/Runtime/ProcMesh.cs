using System.Collections.Generic;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>Small smooth meshes made in code, so the developer models need no
    /// downloaded art and no built-in primitive colliders.</summary>
    public static class ProcMesh
    {
        /// <summary>Round limb along +Y from the origin, with domed ends.</summary>
        public static Mesh Limb(float radiusStart, float radiusEnd, float length, int sides = 12)
        {
            var rings = new List<Vector2>
            {
                new Vector2(0.001f, -radiusStart * 0.6f), new Vector2(radiusStart * 0.75f, -radiusStart * 0.4f),
                new Vector2(radiusStart, 0), new Vector2(radiusEnd, length),
                new Vector2(radiusEnd * 0.75f, length + radiusEnd * 0.4f), new Vector2(0.001f, length + radiusEnd * 0.6f)
            };
            return Revolve(rings, sides, 1f, 1f);
        }

        /// <summary>Open or closed tapered shell, optionally flattened front to back.</summary>
        public static Mesh Tube(float radiusBottom, float radiusTop, float yBottom, float yTop, float depth = 1f, int sides = 16)
        {
            var rings = new List<Vector2>
            {
                new Vector2(0.001f, yBottom), new Vector2(radiusBottom, yBottom),
                new Vector2(radiusTop, yTop), new Vector2(0.001f, yTop)
            };
            return Revolve(rings, sides, 1f, depth);
        }

        public static Mesh Ellipsoid(Vector3 radii, int sides = 16, int stacks = 10)
        {
            var rings = new List<Vector2>();
            for (int i = 0; i <= stacks; i++)
            {
                float a = -Mathf.PI / 2 + Mathf.PI * i / stacks;
                rings.Add(new Vector2(Mathf.Max(0.001f, Mathf.Cos(a)) * radii.x, Mathf.Sin(a) * radii.y));
            }
            return Revolve(rings, sides, 1f, radii.z / radii.x);
        }

        /// <summary>Ring lying in the Y/Z plane (a wheel turning about X).</summary>
        public static Mesh Wheel(float radius, float tube, int sides = 24, int cross = 10)
        {
            var v = new List<Vector3>();
            var t = new List<int>();
            for (int i = 0; i <= sides; i++)
            {
                float a = 2 * Mathf.PI * i / sides;
                Vector3 outward = new Vector3(0, Mathf.Cos(a), Mathf.Sin(a));
                for (int j = 0; j <= cross; j++)
                {
                    float b = 2 * Mathf.PI * j / cross;
                    v.Add(outward * (radius + tube * Mathf.Cos(b)) + Vector3.right * (tube * Mathf.Sin(b)));
                }
            }
            for (int i = 0; i < sides; i++)
                for (int j = 0; j < cross; j++)
                {
                    int a = i * (cross + 1) + j, b = a + cross + 1;
                    t.Add(a); t.Add(b); t.Add(a + 1);
                    t.Add(b); t.Add(b + 1); t.Add(a + 1);
                }
            return Finish(v, t);
        }

        public static Mesh Box(Vector3 size)
        {
            var v = new List<Vector3>();
            var t = new List<int>();
            Vector3 h = size / 2;
            Vector3[] normals = { Vector3.up, Vector3.down, Vector3.left, Vector3.right, Vector3.forward, Vector3.back };
            foreach (Vector3 n in normals)
            {
                Vector3 up = Mathf.Abs(n.y) > 0.5f ? Vector3.forward : Vector3.up;
                Vector3 right = Vector3.Cross(up, n);
                int s = v.Count;
                v.Add(Vector3.Scale(n - right - up, h)); v.Add(Vector3.Scale(n - right + up, h));
                v.Add(Vector3.Scale(n + right + up, h)); v.Add(Vector3.Scale(n + right - up, h));
                t.Add(s); t.Add(s + 2); t.Add(s + 1);
                t.Add(s); t.Add(s + 3); t.Add(s + 2);
            }
            // Make every face point away from the centre.
            for (int i = 0; i < t.Count; i += 3)
            {
                Vector3 a = v[t[i]], b = v[t[i + 1]], c = v[t[i + 2]];
                if (Vector3.Dot(Vector3.Cross(b - a, c - a), a + b + c) < 0) { int swap = t[i + 1]; t[i + 1] = t[i + 2]; t[i + 2] = swap; }
            }
            return Finish(v, t);
        }

        static Mesh Revolve(List<Vector2> rings, int sides, float width, float depth)
        {
            var v = new List<Vector3>();
            var t = new List<int>();
            foreach (Vector2 ring in rings)
                for (int i = 0; i <= sides; i++)
                {
                    float a = 2 * Mathf.PI * i / sides;
                    v.Add(new Vector3(Mathf.Cos(a) * ring.x * width, ring.y, Mathf.Sin(a) * ring.x * depth));
                }
            for (int r = 0; r + 1 < rings.Count; r++)
                for (int i = 0; i < sides; i++)
                {
                    int a = r * (sides + 1) + i, b = a + sides + 1;
                    t.Add(a); t.Add(b); t.Add(a + 1);
                    t.Add(a + 1); t.Add(b); t.Add(b + 1);
                }
            return Finish(v, t);
        }

        static Mesh Finish(List<Vector3> v, List<int> t)
        {
            var m = new Mesh();
            m.SetVertices(v);
            m.SetTriangles(t, 0);
            m.RecalculateNormals();
            m.RecalculateBounds();
            return m;
        }

        public static Transform Joint(string name, Transform parent, Vector3 position)
        {
            var t = new GameObject(name).transform;
            t.SetParent(parent, false);
            t.localPosition = position;
            return t;
        }

        public static Transform Part(string name, Transform parent, Mesh mesh, Material material, Vector3 position, Quaternion rotation)
        {
            var go = new GameObject(name, typeof(MeshFilter), typeof(MeshRenderer));
            go.transform.SetParent(parent, false);
            go.transform.localPosition = position;
            go.transform.localRotation = rotation;
            go.GetComponent<MeshFilter>().sharedMesh = mesh;
            go.GetComponent<MeshRenderer>().sharedMaterial = material;
            return go.transform;
        }

        public static Transform Part(string name, Transform parent, Mesh mesh, Material material, Vector3 position)
        {
            return Part(name, parent, mesh, material, position, Quaternion.identity);
        }

        /// <summary>Rod between two local points.</summary>
        public static Transform Rod(string name, Transform parent, Vector3 from, Vector3 to, float radius, Material material)
        {
            Vector3 d = to - from;
            return Part(name, parent, Limb(radius, radius, d.magnitude, 8), material, from, Quaternion.FromToRotation(Vector3.up, d.normalized));
        }
    }
}
