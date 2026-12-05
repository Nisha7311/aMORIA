using System;

namespace DuoVerse.Core
{
    /// <summary>Approximate sun position (about a degree) for Indian Standard Time.
    /// The equation of time is ignored.</summary>
    public static class SunModel
    {
        const double Rad = Math.PI / 180.0;

        /// <summary>Returns elevation and azimuth in degrees; azimuth clockwise from north.</summary>
        public static double[] Position(double latDeg, double lonDeg, int dayOfYear, double istHour)
        {
            double decl = -23.44 * Math.Cos(Rad * 360.0 / 365.0 * (dayOfYear + 10)) * Rad;
            double solarHour = istHour + (lonDeg - 82.5) / 15.0;
            double h = (solarHour - 12.0) * 15.0 * Rad;
            double lat = latDeg * Rad;
            double sinEl = Math.Sin(lat) * Math.Sin(decl) + Math.Cos(lat) * Math.Cos(decl) * Math.Cos(h);
            double el = Math.Asin(Math.Max(-1, Math.Min(1, sinEl)));
            double az = Math.Atan2(-Math.Cos(decl) * Math.Sin(h),
                Math.Sin(decl) * Math.Cos(lat) - Math.Cos(decl) * Math.Sin(lat) * Math.Cos(h));
            double azDeg = az / Rad;
            if (azDeg < 0) azDeg += 360;
            return new double[] { el / Rad, azDeg };
        }
    }
}
