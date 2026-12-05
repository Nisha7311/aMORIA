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
            Triangle(a, b, c, new Vector2(a.x, a.z), new Vector2(b.x, b.z), new Vector2(c.x, c.z));
        }

        public GameObject Build(string name, Transform parent, Material material, bool collider)
        {
            if (IsEmpty) return null;
            Mesh mesh = new Mesh { name = name, indexFormat = IndexFormat.UInt32 };
            mesh.SetVertices(verts);
            mesh.SetUVs(0, uvs);
            mesh.SetTriangles(tris, 0);
            mesh.RecalculateNormals();
            mesh.RecalculateBounds();
            GameObject go = new GameObject(name);
            go.transform.SetParent(parent, false);
            go.AddComponent<MeshFilter>().sharedMesh = mesh;
            go.AddComponent<MeshRenderer>().sharedMaterial = material;
            if (collider) go.AddComponent<MeshCollider>().sharedMesh = mesh;
            return go;
        }
    }
}
