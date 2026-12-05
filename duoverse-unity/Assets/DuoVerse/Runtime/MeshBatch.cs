using System.Collections.Generic;
using UnityEngine;
using UnityEngine.Rendering;

namespace DuoVerse
{
    /// <summary>Collects flat-shaded geometry and emits one mesh.</summary>
    public class MeshBatch
    {
        readonly List<Vector3> verts = new List<Vector3>();
        readonly List<Vector2> uvs = new List<Vector2>();
        readonly List<int> tris = new List<int>();

        public bool IsEmpty { get { return tris.Count == 0; } }

        /// <summary>Clockwise as seen from the visible side.</summary>
        public void Triangle(Vector3 a, Vector3 b, Vector3 c, Vector2 ua, Vector2 ub, Vector2 uc)
        {
            int n = verts.Count;
            verts.Add(a); verts.Add(b); verts.Add(c);
            uvs.Add(ua); uvs.Add(ub); uvs.Add(uc);
            tris.Add(n); tris.Add(n + 1); tris.Add(n + 2);
        }

        public void Flat(Vector3 a, Vector3 b, Vector3 c)
        {
            // Texture coordinates in metres, projected along the face's main axis.
            Vector3 n = Vector3.Cross(b - a, c - a);
            float x = Mathf.Abs(n.x), y = Mathf.Abs(n.y), z = Mathf.Abs(n.z);
            if (y >= x && y >= z) Triangle(a, b, c, new Vector2(a.x, a.z), new Vector2(b.x, b.z), new Vector2(c.x, c.z));
            else if (x >= z)
            {
                float s = n.x > 0 ? 1 : -1;
                Triangle(a, b, c, new Vector2(a.z * s, a.y), new Vector2(b.z * s, b.y), new Vector2(c.z * s, c.y));
            }
            else
            {
                float s = n.z > 0 ? -1 : 1;
                Triangle(a, b, c, new Vector2(a.x * s, a.y), new Vector2(b.x * s, b.y), new Vector2(c.x * s, c.y));
            }
        }

        /// <summary>Corners as seen from outside: bottom left, top left, top right, bottom right.</summary>
        public void Quad(Vector3 bl, Vector3 tl, Vector3 tr, Vector3 br)
        {
            Flat(bl, tl, tr);
            Flat(bl, tr, br);
        }

        /// <summary>Box turned about the vertical axis. The underside is included.</summary>
        public void Box(Vector3 centre, Vector3 half, float yaw)
        {
            Quaternion q = Quaternion.Euler(0, yaw, 0);
            System.Func<float, float, float, Vector3> p = (x, y, z) => centre + q * new Vector3(x * half.x, y * half.y, z * half.z);
            Quad(p(1, -1, 1), p(1, 1, 1), p(-1, 1, 1), p(-1, -1, 1));
            Quad(p(-1, -1, -1), p(-1, 1, -1), p(1, 1, -1), p(1, -1, -1));
            Quad(p(1, -1, -1), p(1, 1, -1), p(1, 1, 1), p(1, -1, 1));
            Quad(p(-1, -1, 1), p(-1, 1, 1), p(-1, 1, -1), p(-1, -1, -1));
            Quad(p(-1, 1, -1), p(-1, 1, 1), p(1, 1, 1), p(1, 1, -1));
            Quad(p(1, -1, -1), p(1, -1, 1), p(-1, -1, 1), p(-1, -1, -1));
        }

        /// <summary>Solid of revolution with flat sides; profile points are (radius, height).</summary>
        public void Lathe(Vector3 foot, int sides, float yaw, params Vector2[] profile)
        {
            for (int k = 0; k + 1 < profile.Length; k++)
                for (int i = 0; i < sides; i++)
                {
                    float a0 = (yaw + i * 360f / sides) * Mathf.Deg2Rad, a1 = (yaw + (i + 1) * 360f / sides) * Mathf.Deg2Rad;
                    Vector3 u = new Vector3(Mathf.Cos(a0), 0, Mathf.Sin(a0)), v = new Vector3(Mathf.Cos(a1), 0, Mathf.Sin(a1));
                    Vector3 a = foot + u * profile[k].x + Vector3.up * profile[k].y, b = foot + v * profile[k].x + Vector3.up * profile[k].y;
                    Vector3 d = foot + u * profile[k + 1].x + Vector3.up * profile[k + 1].y, e = foot + v * profile[k + 1].x + Vector3.up * profile[k + 1].y;
                    Flat(a, d, e);
                    Flat(a, e, b);
                }
        }

        public GameObject Build(string name, Transform parent, Material material, bool collider)
        {
            if (IsEmpty) return null;
            Mesh mesh = new Mesh { name = name, indexFormat = IndexFormat.UInt32 };
            mesh.SetVertices(verts);
            mesh.SetUVs(0, uvs);
            mesh.SetTriangles(tris, 0);
            mesh.RecalculateNormals();
            mesh.RecalculateTangents();
            mesh.RecalculateBounds();
            GameObject go = new GameObject(name);
            go.transform.SetParent(parent, false);
            go.AddComponent<MeshFilter>().sharedMesh = mesh;
            go.AddComponent<MeshRenderer>().sharedMaterial = material;
            if (collider) go.AddComponent<MeshCollider>().sharedMesh = mesh;
            return go;
        }
    }

    /// <summary>One batch per material and map square, so distant squares can be culled.</summary>
    public class ChunkSet
    {
        readonly Dictionary<KeyValuePair<Vector2Int, Material>, MeshBatch> batches = new Dictionary<KeyValuePair<Vector2Int, Material>, MeshBatch>();
        readonly float size;

        public ChunkSet(float chunkSize) { size = chunkSize; }

        public MeshBatch At(float x, float z, Material material)
        {
            var key = new KeyValuePair<Vector2Int, Material>(new Vector2Int(Mathf.FloorToInt(x / size), Mathf.FloorToInt(z / size)), material);
            MeshBatch b;
            if (!batches.TryGetValue(key, out b)) batches[key] = b = new MeshBatch();
            return b;
        }

        public void Build(Transform parent, params Material[] solid)
        {
            foreach (var pair in batches)
                pair.Value.Build(pair.Key.Value.name + " " + pair.Key.Key, parent, pair.Key.Value, System.Array.IndexOf(solid, pair.Key.Value) >= 0);
        }
    }
}
