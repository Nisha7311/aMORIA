// Tests for the pure classes, runnable without Unity. See README.md.
using System;
using System.Collections;
using System.Collections.Generic;
using System.IO;
using System.Text;
using System.Web.Script.Serialization;
using DuoVerse.Core;

public static class GeoTests
{
    static int passed;
    static List<string> failed;
    static void Check(bool ok, string what) { if (ok) passed++; else failed.Add(what); }
    static bool Near(double a, double b, double tol) { return Math.Abs(a - b) <= tol; }

    public static string Run(string root)
    {
        passed = 0; failed = new List<string>();
        double[] m = GeoProjection.ToLocal(10.7928, 79.1318, 10.7828, 79.1318);
        Check(Near(m[0], 0, 1e-6) && Near(m[1], 1106, 3), "0.01 degree north is about 1106 m");
        m = GeoProjection.ToLocal(10.7828, 79.1418, 10.7828, 79.1318);
        Check(Near(m[0], 1093.6, 3) && Near(m[1], 0, 1e-6), "0.01 degree east is about 1094 m");

        float[] square = { 0, 0, 10, 0, 10, 10, 0, 10, 0, 0 };
        float[] c = PolygonMath.Clean(square);
        Check(c.Length == 8, "closing point removed");
        int[] t = PolygonMath.Triangulate(c);
        Check(t != null && t.Length == 6 && Near(PolygonMath.TriangleAreaSum(c, t), 100, 1e-6), "square area");
        float[] ell = { 0, 0, 0, 10, 5, 10, 5, 5, 10, 5, 10, 0 };
        t = PolygonMath.Triangulate(ell);
        Check(t != null && Near(PolygonMath.TriangleAreaSum(ell, t), 75, 1e-6), "clockwise concave area");
        Check(PolygonMath.Triangulate(new float[] { 0, 0, 5, 5 }) == null, "two points rejected");
        Check(PolygonMath.Triangulate(new float[] { 0, 0, 5, 0, 10, 0 }) == null, "flat outline rejected");

        float[] v = RoadRibbon.Vertices(new float[] { 0, 0, 10, 0 }, 4);
        Check(v.Length == 8 && Near(v[1], 2, 1e-5) && Near(v[3], -2, 1e-5), "ribbon width");
        v = RoadRibbon.Vertices(new float[] { 0, 0, 10, 0, 10, 10 }, 4);
        Check(Near(v[4], 8, 1e-4) && Near(v[5], 2, 1e-4), "mitred corner");
        // Unity treats clockwise-from-above as facing up: cross in x/z must be negative.
        int[] rt = RoadRibbon.Triangles(3);
        bool up = true;
        for (int i = 0; i < rt.Length; i += 3)
        {
            int a = rt[i] * 2, b = rt[i + 1] * 2, d = rt[i + 2] * 2;
            if ((v[b] - v[a]) * (v[d + 1] - v[a + 1]) - (v[b + 1] - v[a + 1]) * (v[d] - v[a]) >= 0) up = false;
        }
        Check(up, "road faces point up");

        string src;
        Check(MapRules.BuildingHeight("6", "", 1, out src) == 6 && src == "osm_height", "height tag");
        Check(Near(MapRules.BuildingHeight("", "3", 1, out src), 9.6, 1e-4) && src == "osm_levels", "levels tag");
        float e = MapRules.BuildingHeight("", "", 12345, out src);
        Check(src == "estimated" && e >= 3.2f && e <= 9.7f, "estimate labelled");
        Check(MapRules.RoadWidth("", "primary", out src) == 10 && src == "estimated", "road width estimate");

        double[] noon = SunModel.Position(10.7828, 79.1318, 80, 12.22);
        Check(Near(noon[0], 79.2, 1.5), "equinox noon elevation " + noon[0]);
        double[] eve = SunModel.Position(10.7828, 79.1318, 80, 18.25);
        Check(Near(eve[0], 0, 2) && Near(eve[1], 270, 2), "equinox sunset in the west " + eve[0] + " " + eve[1]);
        Check(SunModel.Position(10.7828, 79.1318, 80, 0)[0] < -60, "midnight below horizon");

        TerrainGrid grid = new TerrainGrid(0, 0, 10, 2, new float[] { 0, 1, 2, 5 });
        Check(grid.Sample(0, 0) == 0 && grid.Sample(10, 10) == 5, "terrain corners");
        Check(Near(grid.Sample(5, 5), 2.5, 1e-5) && Near(grid.Sample(10, 5), 3, 1e-5), "terrain follows the mesh triangles");
        Check(grid.Sample(-50, 500) == 2, "terrain edge extended");
        float[] dense = TerrainGrid.Densify(new float[] { 0, 0, 10, 0 }, 4);
        Check(dense.Length == 8 && dense[6] == 10 && Near(dense[2], 10.0 / 3, 1e-4), "road densified");
        Check(PolygonMath.Contains(c, 5, 5) && !PolygonMath.Contains(c, 15, 5), "point in outline");
        Check(Near(PolygonMath.DistanceToLine(new float[] { 0, 0, 10, 0 }, 5, 3), 3, 1e-6), "distance to line");

        // Every converted building must be fillable with the same area as its outline.
        JavaScriptSerializer js = new JavaScriptSerializer();
        js.MaxJsonLength = int.MaxValue;
        var data = (Dictionary<string, object>)js.DeserializeObject(File.ReadAllText(Path.Combine(root, "Assets/Resources/Geo/thanjavur_pilot.json"), Encoding.UTF8));
        int n = 0, bad = 0;
        foreach (Dictionary<string, object> b in (IEnumerable)data["buildings"])
        {
            List<float> p = new List<float>();
            foreach (object o in (IEnumerable)b["p"]) p.Add(Convert.ToSingle(o));
            float[] a = p.ToArray();
            int[] tri = PolygonMath.Triangulate(a);
            double area = Math.Abs(PolygonMath.SignedArea(a));
            n++;
            if (tri == null || !Near(PolygonMath.TriangleAreaSum(a, tri), area, Math.Max(0.5, area * 0.005))) bad++;
        }
        Check(n > 1000 && bad == 0, "real buildings filled: " + n + ", wrong: " + bad);

        return "passed: " + passed + "  failed: " + failed.Count + "\n" + string.Join("\n", failed.ToArray()) + "\nreal buildings checked: " + n;
    }
}
