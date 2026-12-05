using System;
using System.Globalization;

namespace DuoVerse.Core
{
    /// <summary>Defaults used where OpenStreetMap gives no measurement. Every value that
    /// comes from here is labelled "estimated" in the data.</summary>
    public static class MapRules
    {
        public const float MetresPerLevel = 3.2f;

        public static bool TryMetres(string tag, out float value)
        {
            value = 0;
            if (string.IsNullOrEmpty(tag)) return false;
            string s = tag.Trim().ToLowerInvariant().Replace("m", "").Trim();
            return float.TryParse(s, NumberStyles.Float, CultureInfo.InvariantCulture, out value) && value > 0 && value < 500;
        }

        public static float BuildingHeight(string heightTag, string levelsTag, long id, out string source)
        {
            float v;
            if (TryMetres(heightTag, out v)) { source = "osm_height"; return v; }
            if (TryMetres(levelsTag, out v) && v < 60) { source = "osm_levels"; return v * MetresPerLevel; }
            source = "estimated";
            long k = Math.Abs(id % 10);
            return k < 4 ? MetresPerLevel : (k < 9 ? 2 * MetresPerLevel : 3 * MetresPerLevel);
        }

        public static float RoadWidth(string widthTag, string kind, out string source)
        {
            float v;
            if (TryMetres(widthTag, out v)) { source = "osm_width"; return v; }
            source = "estimated";
            switch (kind)
            {
                case "trunk": case "primary": return 10f;
                case "secondary": return 8.5f;
                case "tertiary": return 7f;
                case "residential": case "unclassified": return 5f;
                case "living_street": case "service": return 3.5f;
                case "footway": case "path": case "steps": case "pedestrian": case "cycleway": return 2f;
                default: return 4f;
            }
        }
    }
}
