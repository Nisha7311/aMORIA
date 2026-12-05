// Mirrors Assets/Resources/Geo/thanjavur_pilot.json for UnityEngine.JsonUtility.
using System;

namespace DuoVerse
{
    [Serializable] public class GeoPilot
    {
        public string site, source, license, snapshot;
        public double origin_lat, origin_lon;
        public float playable_radius_m, spawn_x, spawn_z;
        public GeoBuilding[] buildings;
        public GeoPart[] parts;
        public GeoRoad[] roads;
        public GeoArea[] areas;
    }

    [Serializable] public class GeoTerrain
    {
        public string source, attribution, classification;
        public float min_x, min_z, spacing, base_elevation_m;
        public int size;
        public float[] heights;
    }

    [Serializable] public class GeoBuilding
    {
        public string id, name, kind, height_source;
        public float height;
        public bool landmark, replaced_by_parts;
        public float[] p;
    }

    [Serializable] public class GeoPart
    {
        public string id, roof_shape;
        public float height, min_height, roof_height;
        public float[] p;
    }

    [Serializable] public class GeoRoad
    {
        public string id, name, kind, width_source;
        public float width;
        public bool bridge, oneway;
        public float[] p;
    }

    [Serializable] public class GeoArea
    {
        public string id, name, kind;
        public float[] p;
    }
}
