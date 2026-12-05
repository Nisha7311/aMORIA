using DuoVerse.Core;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>Sun direction and colour for the site's latitude and an IST clock.</summary>
    public class DayNightCycle : MonoBehaviour
    {
        public Light sun;
        public double latitude = 10.7828, longitude = 79.1318;
        public int dayOfYear = 15;
        [Range(0, 24)] public float hour = 16.5f;
        public float realSecondsPerGameHour = 60f;
        public Color noon = new Color(1f, 0.96f, 0.9f), horizon = new Color(1f, 0.55f, 0.3f);
        public Color dayAmbient = new Color(0.55f, 0.6f, 0.68f), nightAmbient = new Color(0.07f, 0.09f, 0.16f);

        void Update()
        {
            if (realSecondsPerGameHour > 0) hour = Mathf.Repeat(hour + Time.deltaTime / realSecondsPerGameHour, 24f);
            double[] p = SunModel.Position(latitude, longitude, dayOfYear, hour);
            float elevation = (float)p[0];
            // The light points away from the sun, hence the extra half turn.
            sun.transform.rotation = Quaternion.Euler(elevation, (float)p[1] + 180f, 0);
            sun.intensity = Mathf.Clamp01((elevation + 2f) / 15f) * 1.2f;
            sun.color = Color.Lerp(horizon, noon, Mathf.Clamp01(elevation / 25f));
            RenderSettings.ambientLight = Color.Lerp(nightAmbient, dayAmbient, Mathf.Clamp01((elevation + 6f) / 20f));
        }
    }
}
