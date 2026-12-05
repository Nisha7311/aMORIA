// Pure C# (C# 5 syntax, no UnityEngine) so it can be tested without a Unity Editor.
using System;

namespace DuoVerse.Core
{
    /// <summary>Local tangent-plane projection in metres: x = east, z = north.
    /// Adequate for an area a few kilometres wide.</summary>
    public static class GeoProjection
    {
        public static double MetresPerDegreeLat(double latDeg)
        {
            double p = latDeg * Math.PI / 180.0;
            return 111132.92 - 559.82 * Math.Cos(2 * p) + 1.175 * Math.Cos(4 * p);
        }

        public static double MetresPerDegreeLon(double latDeg)
        {
            double p = latDeg * Math.PI / 180.0;
            return 111412.84 * Math.Cos(p) - 93.5 * Math.Cos(3 * p);
        }

        public static double[] ToLocal(double lat, double lon, double originLat, double originLon)
        {
            return new double[]
            {
                (lon - originLon) * MetresPerDegreeLon(originLat),
                (lat - originLat) * MetresPerDegreeLat(originLat)
            };
        }
    }
}
