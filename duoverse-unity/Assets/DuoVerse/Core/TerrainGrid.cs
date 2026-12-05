// Pure C# (C# 5 syntax, no UnityEngine) so it can be tested without a Unity Editor.
using System;
using System.Collections.Generic;

namespace DuoVerse.Core
{
    /// <summary>Ground heights on a square grid in local metres, row by row from south
    /// to north, each row west to east. Heights are relative to the grid's own base.</summary>
    public class TerrainGrid
    {
        public readonly float MinX, MinZ, Spacing;
        public readonly int Size;
        readonly float[] heights;

        public TerrainGrid(float minX, float minZ, float spacing, int size, float[] values)
        {
            if (size < 2 || spacing <= 0 || values == null || values.Length != size * size)
                throw new ArgumentException("Terrain grid does not match its size");
            MinX = minX; MinZ = minZ; Spacing = spacing; Size = size; heights = values;
        }

        public float Extent { get { return (Size - 1) * Spacing; } }

        public float At(int column, int row) { return heights[row * Size + column]; }

        /// <summary>Height on the same two triangles per cell that the ground mesh uses
        /// (split from south-west to north-east). Outside the grid the edge is extended.</summary>
        public float Sample(float x, float z)
        {
            float u = Math.Max(0f, Math.Min((x - MinX) / Spacing, Size - 1));
            float v = Math.Max(0f, Math.Min((z - MinZ) / Spacing, Size - 1));
            int c = Math.Min((int)u, Size - 2), r = Math.Min((int)v, Size - 2);
            float fu = u - c, fv = v - r;
            float sw = At(c, r), se = At(c + 1, r), nw = At(c, r + 1), ne = At(c + 1, r + 1);
            return fu >= fv ? sw + (se - sw) * fu + (ne - se) * fv
                            : sw + (ne - nw) * fu + (nw - sw) * fv;
        }

        public float LowestUnder(float[] outline)
        {
            float low = float.MaxValue;
            for (int i = 0; i + 1 < outline.Length; i += 2) low = Math.Min(low, Sample(outline[i], outline[i + 1]));
            return low;
        }

        /// <summary>Adds points so that no segment of the line is longer than maxStep,
        /// letting a road strip follow the ground.</summary>
        public static float[] Densify(float[] line, float maxStep)
        {
            if (line.Length < 4 || maxStep <= 0) return line;
            List<float> r = new List<float>();
            for (int i = 0; i + 3 < line.Length; i += 2)
            {
                float dx = line[i + 2] - line[i], dz = line[i + 3] - line[i + 1];
                int steps = Math.Max(1, (int)Math.Ceiling(Math.Sqrt(dx * dx + dz * dz) / maxStep));
                for (int s = 0; s < steps; s++)
                {
                    r.Add(line[i] + dx * s / steps);
                    r.Add(line[i + 1] + dz * s / steps);
                }
            }
            r.Add(line[line.Length - 2]);
            r.Add(line[line.Length - 1]);
            return r.ToArray();
        }
    }
}
