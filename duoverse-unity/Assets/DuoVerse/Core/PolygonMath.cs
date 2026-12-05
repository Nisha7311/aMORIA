using System;
using System.Collections.Generic;

namespace DuoVerse.Core
{
    /// <summary>Polygons are flat arrays x0,z0,x1,z1,...</summary>
    public static class PolygonMath
    {
        const double Eps = 1e-7;

        /// <summary>Removes repeated points, including a repeated closing point.</summary>
        public static float[] Clean(float[] p)
        {
            List<float> r = new List<float>();
            for (int i = 0; i + 1 < p.Length; i += 2)
            {
                int n = r.Count;
                if (n >= 2 && Math.Abs(r[n - 2] - p[i]) < 0.01f && Math.Abs(r[n - 1] - p[i + 1]) < 0.01f) continue;
                r.Add(p[i]);
                r.Add(p[i + 1]);
            }
            while (r.Count >= 4 && Math.Abs(r[0] - r[r.Count - 2]) < 0.01f && Math.Abs(r[1] - r[r.Count - 1]) < 0.01f)
                r.RemoveRange(r.Count - 2, 2);
            return r.ToArray();
        }

        /// <summary>Positive when counter-clockwise in the x/z plane.</summary>
        public static double SignedArea(float[] p)
        {
            double a = 0;
            int n = p.Length / 2;
            for (int i = 0; i < n; i++)
            {
                int j = (i + 1) % n;
                a += (double)p[i * 2] * p[j * 2 + 1] - (double)p[j * 2] * p[i * 2 + 1];
            }
            return a / 2;
        }

        static double Cross(float[] p, int a, int b, int c)
        {
            double abx = p[b * 2] - (double)p[a * 2], abz = p[b * 2 + 1] - (double)p[a * 2 + 1];
            double acx = p[c * 2] - (double)p[a * 2], acz = p[c * 2 + 1] - (double)p[a * 2 + 1];
            return abx * acz - abz * acx;
        }

        static bool InTriangle(float[] p, int q, int a, int b, int c)
        {
            return Cross(p, a, b, q) >= -Eps && Cross(p, b, c, q) >= -Eps && Cross(p, c, a, q) >= -Eps;
        }

        static bool Same(float[] p, int a, int b)
        {
            return p[a * 2] == p[b * 2] && p[a * 2 + 1] == p[b * 2 + 1];
        }

        /// <summary>Ear clipping for a simple polygon. Returns vertex indices, three per
        /// triangle, counter-clockwise in x/z; null if the outline cannot be filled
        /// (for example self-intersecting).</summary>
        public static int[] Triangulate(float[] p)
        {
            int n = p.Length / 2;
            if (n < 3 || Math.Abs(SignedArea(p)) < Eps) return null;
            List<int> v = new List<int>();
            for (int i = 0; i < n; i++) v.Add(i);
            if (SignedArea(p) < 0) v.Reverse();
            List<int> tris = new List<int>();
            while (v.Count > 3)
            {
                bool clipped = false;
                for (int i = 0; i < v.Count; i++)
                {
                    int a = v[(i + v.Count - 1) % v.Count], b = v[i], c = v[(i + 1) % v.Count];
                    double cr = Cross(p, a, b, c);
                    if (Math.Abs(cr) <= Eps) { v.RemoveAt(i); clipped = true; break; }
                    if (cr < 0) continue;
                    bool blocked = false;
                    foreach (int q in v)
                    {
                        if (q == a || q == b || q == c || Same(p, q, a) || Same(p, q, b) || Same(p, q, c)) continue;
                        if (InTriangle(p, q, a, b, c)) { blocked = true; break; }
                    }
                    if (blocked) continue;
                    tris.Add(a); tris.Add(b); tris.Add(c);
                    v.RemoveAt(i);
                    clipped = true;
                    break;
                }
                if (!clipped) return null;
            }
            if (Math.Abs(Cross(p, v[0], v[1], v[2])) > Eps) { tris.Add(v[0]); tris.Add(v[1]); tris.Add(v[2]); }
            return tris.ToArray();
        }

        public static bool Contains(float[] p, float x, float z)
        {
            bool inside = false;
            int n = p.Length / 2;
            for (int i = 0, j = n - 1; i < n; j = i++)
            {
                float xi = p[i * 2], zi = p[i * 2 + 1], xj = p[j * 2], zj = p[j * 2 + 1];
                if ((zi > z) != (zj > z) && x < (xj - xi) * (z - zi) / (zj - zi) + xi) inside = !inside;
            }
            return inside;
        }

        /// <summary>Shortest distance from a point to an open line.</summary>
        public static double DistanceToLine(float[] line, float x, float z)
        {
            double best = double.MaxValue;
            for (int i = 0; i + 3 < line.Length; i += 2)
            {
                double ax = line[i], az = line[i + 1], dx = line[i + 2] - ax, dz = line[i + 3] - az;
                double len = dx * dx + dz * dz;
                double t = len < 1e-9 ? 0 : Math.Max(0, Math.Min(1, ((x - ax) * dx + (z - az) * dz) / len));
                double ex = ax + dx * t - x, ez = az + dz * t - z;
                best = Math.Min(best, Math.Sqrt(ex * ex + ez * ez));
            }
            return best;
        }

        public static double TriangleAreaSum(float[] p, int[] t)
        {
            double s = 0;
            for (int i = 0; i < t.Length; i += 3) s += Cross(p, t[i], t[i + 1], t[i + 2]) / 2;
            return s;
        }
    }
}
