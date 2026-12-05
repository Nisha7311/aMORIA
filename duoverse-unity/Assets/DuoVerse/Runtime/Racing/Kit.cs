using System.Collections.Generic;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>Template materials and fonts, stored in Resources so every scene and
    /// run-time built model can use shaders that are included in the app.</summary>
    public class Kit : ScriptableObject
    {
        public Material lit, glow, glass, road, ground, concrete, grass, stone, plaster, sky;
        public Font font, icons;

        static Kit kit;
        static readonly Dictionary<string, Material> cache = new Dictionary<string, Material>();

        public static Kit Get { get { if (kit == null) kit = Resources.Load<Kit>("Kit"); return kit; } }

        public static Material Solid(Color color, float smoothness = 0.3f, float metallic = 0f)
        {
            string key = "s" + ColorUtility.ToHtmlStringRGBA(color) + smoothness + "/" + metallic;
            Material m;
            if (cache.TryGetValue(key, out m) && m != null) return m;
            m = new Material(Get.lit) { name = key };
            m.SetColor("_BaseColor", color);
            m.SetFloat("_Smoothness", smoothness);
            m.SetFloat("_Metallic", metallic);
            cache[key] = m;
            return m;
        }

        public static Material Neon(Color color, float strength = 2.5f)
        {
            string key = "n" + ColorUtility.ToHtmlStringRGBA(color) + strength;
            Material m;
            if (cache.TryGetValue(key, out m) && m != null) return m;
            m = new Material(Get.glow) { name = key };
            m.SetColor("_BaseColor", color);
            m.SetColor("_EmissionColor", color.linear * strength);
            cache[key] = m;
            return m;
        }

        public static Material Tinted(Material source, Color tint)
        {
            string key = "t" + source.name + ColorUtility.ToHtmlStringRGBA(tint);
            Material m;
            if (cache.TryGetValue(key, out m) && m != null) return m;
            m = new Material(source) { name = key };
            m.SetColor("_BaseColor", tint);
            cache[key] = m;
            return m;
        }

        public static Color Rgb(uint value)
        {
            return new Color32((byte)(value >> 16), (byte)(value >> 8), (byte)value, 255);
        }
    }
}
