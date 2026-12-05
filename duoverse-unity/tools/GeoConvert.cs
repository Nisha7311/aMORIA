// Converts the Overpass extract into the pilot data file and a reference map (View A).
// Compiled with the .NET Framework compiler built into Windows (C# 5). See README.md.
using System;
using System.Collections;
using System.Collections.Generic;
using System.Globalization;
using System.IO;
using System.Linq;
using System.Text;
using System.Web.Script.Serialization;
using DuoVerse.Core;

public static class GeoConvert
{
    const double OriginLat = 10.7828, OriginLon = 79.1318, Keep = 700;
    static readonly CultureInfo Inv = CultureInfo.InvariantCulture;
    static List<object> buildings, roads, areas, lines, points;
    static List<string> skipped;
    static int partCount;
    const long TempleOutline = 120390896;

    static Dictionary<string, object> D(object o) { return (Dictionary<string, object>)o; }
    static object[] A(object o) { ArrayList l = o as ArrayList; return l != null ? l.ToArray() : (object[])o; }
    static string S(Dictionary<string, object> d, string k) { object v; return d != null && d.TryGetValue(k, out v) && v != null ? Convert.ToString(v, Inv) : ""; }
    static double N(Dictionary<string, object> d, string k) { return Convert.ToDouble(d[k], Inv); }
    static Dictionary<string, object> Obj(params object[] kv)
    {
        Dictionary<string, object> d = new Dictionary<string, object>();
        for (int i = 0; i < kv.Length; i += 2) d[(string)kv[i]] = kv[i + 1];
        return d;
    }
    static string Name(Dictionary<string, object> t) { string n = S(t, "name:en"); return n != "" ? n : S(t, "name"); }

    static float[] Local(object[] geom)
    {
        List<float> r = new List<float>();
        foreach (object o in geom)
        {
            if (o == null) continue;
            double[] m = GeoProjection.ToLocal(N(D(o), "lat"), N(D(o), "lon"), OriginLat, OriginLon);
            r.Add((float)Math.Round(m[0], 2));
            r.Add((float)Math.Round(m[1], 2));
        }
        return r.ToArray();
    }
    static bool Closed(float[] p) { return p.Length >= 8 && p[0] == p[p.Length - 2] && p[1] == p[p.Length - 1]; }
    static string Key(object o) { return S(D(o), "lat") + "," + S(D(o), "lon"); }

    /// <summary>Joins the outer member ways of a relation into closed rings.</summary>
    static List<object[]> Rings(object[] members)
    {
        List<List<object>> segs = new List<List<object>>();
        foreach (object o in members)
        {
            Dictionary<string, object> m = D(o);
            if (S(m, "type") == "way" && S(m, "role") == "outer" && m.ContainsKey("geometry")) segs.Add(A(m["geometry"]).ToList());
        }
        List<object[]> rings = new List<object[]>();
        while (segs.Count > 0)
        {
            List<object> cur = segs[0];
            segs.RemoveAt(0);
            bool grew = true;
            while (grew && Key(cur[0]) != Key(cur[cur.Count - 1]))
            {
                grew = false;
                for (int i = 0; i < segs.Count; i++)
                {
                    List<object> s = segs[i];
                    string end = Key(cur[cur.Count - 1]);
                    if (Key(s[s.Count - 1]) == end) s.Reverse();
                    if (Key(s[0]) != end) continue;
                    cur.AddRange(s.Skip(1));
                    segs.RemoveAt(i);
                    grew = true;
                    break;
                }
            }
            if (Key(cur[0]) == Key(cur[cur.Count - 1])) rings.Add(cur.ToArray());
        }
        return rings;
    }

    static void AddBuilding(string id, long num, Dictionary<string, object> t, float[] p)
    {
        float[] c = PolygonMath.Clean(p);
        if (PolygonMath.Triangulate(c) == null) { skipped.Add(id + " building outline cannot be filled"); return; }
        string src;
        float h = MapRules.BuildingHeight(S(t, "height"), S(t, "building:levels"), num, out src);
        bool landmark = (S(t, "name:en") + " " + S(t, "name")).Contains("Brihad");
        buildings.Add(Obj("id", id, "name", Name(t), "kind", S(t, "building"), "height", Math.Round(h, 2), "height_source", src, "landmark", landmark, "replaced_by_parts", num == TempleOutline, "p", c));
    }

    static void AddRoad(string id, Dictionary<string, object> t, float[] p)
    {
        // Keep runs of vertices that are, or neighbour, a vertex inside the kept radius.
        int n = p.Length / 2, part = 0;
        List<float> run = new List<float>();
        for (int i = 0; i < n; i++)
        {
            bool near = false;
            for (int j = i - 1; j <= i + 1; j++)
                if (j >= 0 && j < n && Math.Sqrt(p[2 * j] * p[2 * j] + p[2 * j + 1] * p[2 * j + 1]) <= Keep) near = true;
            if (near) { run.Add(p[2 * i]); run.Add(p[2 * i + 1]); }
            if ((!near || i == n - 1) && run.Count > 0)
            {
                if (run.Count >= 4)
                {
                    string src;
                    float w = MapRules.RoadWidth(S(t, "width"), S(t, "highway"), out src);
                    roads.Add(Obj("id", id + "/" + part++, "name", Name(t), "kind", S(t, "highway"), "width", w, "width_source", src,
                        "bridge", S(t, "bridge") != "", "oneway", S(t, "oneway") == "yes", "p", run.ToArray()));
                }
                run.Clear();
            }
        }
    }

    static string AreaKind(Dictionary<string, object> t)
    {
        if (S(t, "natural") == "water" || S(t, "waterway") == "riverbank") return "water";
        if (S(t, "historic") != "") return "historic";
        if (S(t, "leisure") != "") return "leisure:" + S(t, "leisure");
        if (S(t, "landuse") != "") return "landuse:" + S(t, "landuse");
        if (S(t, "waterway") != "") return "waterway:" + S(t, "waterway");
        if (S(t, "barrier") != "") return "wall";
        string a = S(t, "amenity");
        return a != "" ? a : "other";
    }

    public static string Run(string root)
    {
        buildings = new List<object>(); roads = new List<object>(); areas = new List<object>();
        lines = new List<object>(); points = new List<object>(); skipped = new List<string>();
        JavaScriptSerializer js = new JavaScriptSerializer();
        js.MaxJsonLength = int.MaxValue;
        Dictionary<string, object> raw = D(js.DeserializeObject(File.ReadAllText(Path.Combine(root, "GeoData/raw/thanjavur_osm_overpass.json"), Encoding.UTF8)));
        string snapshot = S(D(raw["osm3s"]), "timestamp_osm_base");

        foreach (object o in A(raw["elements"]))
        {
            Dictionary<string, object> e = D(o);
            Dictionary<string, object> t = e.ContainsKey("tags") ? D(e["tags"]) : new Dictionary<string, object>();
            string type = S(e, "type"), id = type + "/" + S(e, "id");
            long num = Convert.ToInt64(e["id"], Inv);
            if (type == "node")
            {
                double[] m = GeoProjection.ToLocal(N(e, "lat"), N(e, "lon"), OriginLat, OriginLon);
                string k = S(t, "historic") != "" ? "historic:" + S(t, "historic") : S(t, "amenity");
                points.Add(Obj("id", id, "name", Name(t), "kind", k, "x", Math.Round(m[0], 2), "z", Math.Round(m[1], 2)));
            }
            else if (type == "relation")
            {
                if (S(t, "type") == "site") { skipped.Add(id + " site relation, no outline (" + Name(t) + ")"); continue; }
                List<object[]> rings = Rings(A(e["members"]));
                if (rings.Count == 0) { skipped.Add(id + " no closed outer ring (" + Name(t) + ")"); continue; }
                for (int i = 0; i < rings.Count; i++)
                {
                    if (S(t, "building") != "") AddBuilding(id + "/" + i, num, t, Local(rings[i]));
                    else areas.Add(Obj("id", id + "/" + i, "name", Name(t), "kind", AreaKind(t), "p", PolygonMath.Clean(Local(rings[i]))));
                }
            }
            else
            {
                float[] p = Local(A(e["geometry"]));
                if (S(t, "building") != "")
                {
                    if (Closed(p)) AddBuilding(id, num, t, p); else skipped.Add(id + " open building way");
                }
                else if (S(t, "highway") != "") AddRoad(id, t, p);
                else
                {
                    string kind = AreaKind(t);
                    if (Closed(p) && kind != "wall") areas.Add(Obj("id", id, "name", Name(t), "kind", kind, "p", PolygonMath.Clean(p)));
                    else lines.Add(Obj("id", id, "name", Name(t), "kind", kind, "p", p));
                }
            }
        }

        // 3D parts of the temple (OpenStreetMap "building:part" ways with heights).
        List<object> parts = new List<object>();
        Dictionary<string, object> extra = D(js.DeserializeObject(File.ReadAllText(Path.Combine(root, "GeoData/raw/thanjavur_osm_parts.json"), Encoding.UTF8)));
        foreach (object o in A(extra["elements"]))
        {
            Dictionary<string, object> e = D(o);
            Dictionary<string, object> t = e.ContainsKey("tags") ? D(e["tags"]) : new Dictionary<string, object>();
            if (S(t, "building:part") == "") continue;
            float[] p = PolygonMath.Clean(Local(A(e["geometry"])));
            float h, min, roof;
            if (!MapRules.TryMetres(S(t, "height"), out h) || PolygonMath.Triangulate(p) == null) { skipped.Add("way/" + S(e, "id") + " part without height or fillable outline"); continue; }
            MapRules.TryMetres(S(t, "min_height"), out min);
            MapRules.TryMetres(S(t, "roof:height"), out roof);
            parts.Add(Obj("id", "way/" + S(e, "id"), "height", h, "min_height", min, "roof_height", Math.Min(roof, h - min), "roof_shape", S(t, "roof:shape"), "p", p));
        }
        partCount = parts.Count;

        // Spawn on the drivable road vertex nearest to a point 250 m east of the origin.
        double best = double.MaxValue; float sx = 0, sz = 0;
        string[] drivable = { "primary", "secondary", "tertiary", "residential", "unclassified" };
        foreach (Dictionary<string, object> r in roads)
        {
            if (!drivable.Contains((string)r["kind"])) continue;
            float[] p = (float[])r["p"];
            for (int i = 0; i < p.Length; i += 2)
            {
                double d = Math.Pow(p[i] - 250, 2) + Math.Pow(p[i + 1], 2);
                if (d < best) { best = d; sx = p[i]; sz = p[i + 1]; }
            }
        }

        Dictionary<string, object> data = Obj("site", "Thanjavur, Brihadeeswarar Temple", "origin_lat", OriginLat, "origin_lon", OriginLon,
            "playable_radius_m", 500, "source", "OpenStreetMap contributors, via Overpass API", "license", "ODbL 1.0", "snapshot", snapshot,
            "spawn_x", sx, "spawn_z", sz, "buildings", buildings, "parts", parts, "roads", roads, "areas", areas, "lines", lines, "points", points);
        UTF8Encoding utf8 = new UTF8Encoding(false);
        File.WriteAllText(Path.Combine(root, "Assets/Resources/Geo/thanjavur_pilot.json"), js.Serialize(data), utf8);
        WriteMap(Path.Combine(root, "GeoData/thanjavur_reference_map.svg"), snapshot, sx, sz, utf8);
        return Report(sx, sz);
    }

    static string Pts(float[] p)
    {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < p.Length; i += 2) s.AppendFormat(Inv, "{0:0.#},{1:0.#} ", p[i], -p[i + 1]);
        return s.ToString();
    }

    static void WriteMap(string path, string snapshot, float sx, float sz, Encoding enc)
    {
        StringBuilder s = new StringBuilder();
        s.AppendLine("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"-620 -650 1240 1300\" width=\"1240\" height=\"1300\" font-family=\"sans-serif\">");
        s.AppendLine("<rect x=\"-620\" y=\"-650\" width=\"1240\" height=\"1300\" fill=\"#f4f1ea\"/>");
        foreach (Dictionary<string, object> a in areas)
        {
            string k = (string)a["kind"];
            string f = k == "water" ? "#9cc7e8" : (k.StartsWith("leisure") || k.Contains("grass") || k.Contains("forest")) ? "#cfe3bd" : "#ebe5d8";
            s.AppendFormat("<polygon points=\"{0}\" fill=\"{1}\"/>\n", Pts((float[])a["p"]), f);
        }
        foreach (Dictionary<string, object> l in lines)
            s.AppendFormat("<polyline points=\"{0}\" fill=\"none\" stroke=\"{1}\" stroke-width=\"2\"/>\n", Pts((float[])l["p"]), ((string)l["kind"]).StartsWith("waterway") ? "#6fa8d8" : "#8a6d4b");
        foreach (Dictionary<string, object> r in roads)
            s.AppendFormat(Inv, "<polyline points=\"{0}\" fill=\"none\" stroke=\"#8f8f8f\" stroke-width=\"{1}\" stroke-linejoin=\"round\" stroke-linecap=\"round\"/>\n", Pts((float[])r["p"]), r["width"]);
        foreach (Dictionary<string, object> b in buildings)
        {
            string f = (bool)b["landmark"] ? "#c0392b" : (string)b["height_source"] != "estimated" ? "#d98c3f" : "#b9ad9c";
            s.AppendFormat("<polygon points=\"{0}\" fill=\"{1}\"/>\n", Pts((float[])b["p"]), f);
        }
        s.AppendLine("<circle cx=\"0\" cy=\"0\" r=\"500\" fill=\"none\" stroke=\"#c0392b\" stroke-dasharray=\"8 6\" stroke-width=\"2\"/>");
        s.AppendFormat(Inv, "<circle cx=\"{0}\" cy=\"{1}\" r=\"7\" fill=\"#1f6f43\"/><text x=\"{2}\" y=\"{1}\" font-size=\"18\">spawn</text>\n", sx, -sz, sx + 10);
        s.AppendLine("<text x=\"-600\" y=\"-622\" font-size=\"24\">Thanjavur pilot: geographic reference (10.7828 N, 79.1318 E), north up</text>");
        s.AppendLine("<text x=\"-600\" y=\"-596\" font-size=\"16\">Red: temple by name. Orange: height mapped. Grey: height estimated. Dashed circle: 500 m.</text>");
        s.AppendLine("<line x1=\"-600\" y1=\"610\" x2=\"-500\" y2=\"610\" stroke=\"#000\" stroke-width=\"4\"/><text x=\"-490\" y=\"616\" font-size=\"16\">100 m</text>");
        s.AppendFormat("<text x=\"-600\" y=\"640\" font-size=\"16\">Map data (c) OpenStreetMap contributors, ODbL. Snapshot {0}</text>\n</svg>\n", snapshot);
        File.WriteAllText(path, s.ToString(), enc);
    }

    static string Report(float sx, float sz)
    {
        StringBuilder s = new StringBuilder();
        List<Dictionary<string, object>> b = buildings.Cast<Dictionary<string, object>>().ToList();
        List<Dictionary<string, object>> r = roads.Cast<Dictionary<string, object>>().ToList();
        s.AppendLine("buildings: " + b.Count + " (first vertex within 500 m: " + b.Count(x => { float[] p = (float[])x["p"]; return p[0] * p[0] + p[1] * p[1] <= 250000; }) + ")");
        foreach (var g in b.GroupBy(x => (string)x["height_source"])) s.AppendLine("  height " + g.Key + ": " + g.Count());
        s.AppendLine("named buildings: " + b.Count(x => (string)x["name"] != "") + "  landmark outlines: " + b.Count(x => (bool)x["landmark"]));
        double len = 0;
        foreach (var x in r) { float[] p = (float[])x["p"]; for (int i = 2; i < p.Length; i += 2) len += Math.Sqrt(Math.Pow(p[i] - p[i - 2], 2) + Math.Pow(p[i + 1] - p[i - 1], 2)); }
        s.AppendLine("road pieces: " + r.Count + "  length km: " + Math.Round(len / 1000, 1));
        foreach (var g in r.GroupBy(x => (string)x["width_source"])) s.AppendLine("  width " + g.Key + ": " + g.Count());
        s.AppendLine("areas: " + areas.Count + " (water " + areas.Cast<Dictionary<string, object>>().Count(x => (string)x["kind"] == "water") + ")  lines: " + lines.Count + "  points: " + points.Count);
        s.AppendLine("spawn: " + sx.ToString(Inv) + ", " + sz.ToString(Inv));
        s.AppendLine("temple 3D parts: " + partCount);
        s.AppendLine("skipped: " + skipped.Count);
        foreach (string x in skipped) s.AppendLine("  " + x);
        return s.ToString();
    }
}
