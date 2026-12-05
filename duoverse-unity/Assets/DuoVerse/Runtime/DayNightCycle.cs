using DuoVerse.Core;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>Sun direction, sky, ambient light and haze for the site's latitude and an
    /// IST clock.</summary>
    public class DayNightCycle : MonoBehaviour
    {
        public Light sun;
        public Material sky;
        public double latitude = 10.7828, longitude = 79.1318;
        public int dayOfYear = 15;
        [Range(0, 24)] public float hour = 9.5f;
        public float realSecondsPerGameHour = 150f;
        public float brighten = 1f;
        public Color noon = new Color(1f, 0.95f, 0.86f), horizon = new Color(1f, 0.52f, 0.25f);

        Material live;

        void Start()
        {
            if (sky != null) { live = new Material(sky); RenderSettings.skybox = live; }
            Apply();
        }

        void Update()
        {
            if (PlayerInput.TakeTime()) hour = hour < 12f ? 13f : hour < 17f ? 17.3f : hour < 19f ? 20f : 8f;
            if (realSecondsPerGameHour > 0) hour = Mathf.Repeat(hour + Time.deltaTime / realSecondsPerGameHour, 24f);
            Apply();
        }

        public void Apply()
        {
            double[] p = SunModel.Position(latitude, longitude, dayOfYear, hour);
            float elevation = (float)p[0];
            float day = Mathf.Clamp01((elevation + 6f) / 20f);
            float high = Mathf.Clamp01(elevation / 28f);
            // The light points away from the sun, hence the extra half turn.
            sun.transform.rotation = Quaternion.Euler(Mathf.Max(elevation, 2f), (float)p[1] + 180f, 0);
            sun.intensity = Mathf.Lerp(0.12f, 1.45f, Mathf.Clamp01((elevation + 2f) / 15f));
            sun.color = elevation < -2f ? new Color(0.45f, 0.56f, 0.85f) : Color.Lerp(horizon, noon, high);
            RenderSettings.sun = sun;

            Color zenith = Color.Lerp(new Color(0.07f, 0.09f, 0.17f), new Color(0.56f, 0.68f, 0.88f), day);
            Color haze = Color.Lerp(new Color(0.06f, 0.07f, 0.12f), Color.Lerp(new Color(0.88f, 0.6f, 0.45f), new Color(0.73f, 0.79f, 0.84f), high), day);
            Color earth = Color.Lerp(new Color(0.04f, 0.04f, 0.05f), new Color(0.34f, 0.28f, 0.21f), day);
            zenith *= brighten; earth *= brighten;
            RenderSettings.ambientSkyColor = zenith;
            RenderSettings.ambientEquatorColor = Color.Lerp(haze, zenith, 0.4f) * 0.85f * brighten;
            RenderSettings.ambientGroundColor = earth;
            RenderSettings.fogColor = haze;
            Material m = live != null ? live : sky;
            if (m != null)
            {
                m.SetFloat("_Exposure", Mathf.Lerp(0.2f, 1.35f, day));
                m.SetFloat("_AtmosphereThickness", Mathf.Lerp(1.4f, 1.0f, high));
            }
        }
    }
}
