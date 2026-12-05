using System;

namespace DuoVerse.Core
{
    /// <summary>Turns a centre line into a flat strip with mitred joints.</summary>
    public static class RoadRibbon
    {
        const double MiterLimit = 2.5;

        /// <summary>Returns left,right vertex pairs as x,z; null for fewer than two points.</summary>
        public static float[] Vertices(float[] line, float width)
        {
            int n = line.Length / 2;
            if (n < 2) return null;
            float[] r = new float[n * 4];
            double half = width / 2.0;
            for (int i = 0; i < n; i++)
            {
                double[] before = i > 0 ? Normal(line, i - 1) : Normal(line, i);
                double[] after = i < n - 1 ? Normal(line, i) : before;
                double mx = before[0] + after[0], mz = before[1] + after[1];
                double len = Math.Sqrt(mx * mx + mz * mz);
                double scale = half;
                if (len < 1e-6) { mx = after[0]; mz = after[1]; }
                else
                {
                    mx /= len; mz /= len;
                    double d = mx * after[0] + mz * after[1];
                    scale = half / Math.Max(d, 1.0 / MiterLimit);
                }
                r[i * 4] = (float)(line[i * 2] + mx * scale);
                r[i * 4 + 1] = (float)(line[i * 2 + 1] + mz * scale);
                r[i * 4 + 2] = (float)(line[i * 2] - mx * scale);
                r[i * 4 + 3] = (float)(line[i * 2 + 1] - mz * scale);
            }
            return r;
        }

        /// <summary>Triangle indices with upward faces in Unity (clockwise seen from above).</summary>
        public static int[] Triangles(int pointCount)
        {
            if (pointCount < 2) return new int[0];
            int[] t = new int[(pointCount - 1) * 6];
            for (int i = 0; i < pointCount - 1; i++)
            {
                int l = i * 2, rr = l + 1, l2 = l + 2, r2 = l + 3, o = i * 6;
                t[o] = l; t[o + 1] = l2; t[o + 2] = rr;
                t[o + 3] = rr; t[o + 4] = l2; t[o + 5] = r2;
            }
            return t;
        }

        static double[] Normal(float[] line, int seg)
        {
            double dx = line[seg * 2 + 2] - (double)line[seg * 2];
            double dz = line[seg * 2 + 3] - (double)line[seg * 2 + 1];
            double len = Math.Sqrt(dx * dx + dz * dz);
            if (len < 1e-9) return new double[] { 0, 1 };
            return new double[] { -dz / len, dx / len };
        }
    }
}
