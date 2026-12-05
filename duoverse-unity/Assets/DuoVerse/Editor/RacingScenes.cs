using System.IO;
using UnityEditor;
using UnityEditor.SceneManagement;
using UnityEngine;
using UnityEngine.Rendering;
using UnityEngine.Rendering.Universal;
using UnityEngine.SceneManagement;

namespace DuoVerse.EditorTools
{
    /// <summary>The dashboard and race scenes, the shared material kit and the scene list.</summary>
    public static partial class PilotSceneBuilder
    {
        public const string HubPath = Folder + "/Hub.unity", RacePath = Folder + "/Race.unity";

        public static string[] AllScenes { get { return new[] { HubPath, RacePath, ScenePath }; } }

        public static void Create()
        {
            AssetDatabase.DeleteAsset(Folder + "/Grade.asset");
            CreateWorld();
            MakeKit();
            CreateHub();
            CreateRace();
            var list = new EditorBuildSettingsScene[AllScenes.Length];
            for (int i = 0; i < list.Length; i++) list[i] = new EditorBuildSettingsScene(AllScenes[i], true);
            EditorBuildSettings.scenes = list;
            AssetDatabase.SaveAssets();
        }

        static void MakeKit()
        {
            Directory.CreateDirectory("Assets/Resources");
            const string path = "Assets/Resources/Kit.asset";
            Kit kit = AssetDatabase.LoadAssetAtPath<Kit>(path);
            if (kit == null)
            {
                kit = ScriptableObject.CreateInstance<Kit>();
                AssetDatabase.CreateAsset(kit, path);
            }
            kit.lit = Mat("Kit surface", Color.white, 0.4f);
            kit.glow = Glow("Kit neon", Color.white, 2f);
            kit.glass = Mat("Kit glass", new Color(0.04f, 0.07f, 0.1f), 0.95f, 0.6f);
            kit.road = Textured("Kit road", "road", 5f, new Color(0.62f, 0.64f, 0.75f), 0.55f);
            kit.ground = Textured("Kit ground", "ground", 6f, new Color(0.8f, 0.68f, 0.55f), 0.05f);
            kit.concrete = Textured("Kit concrete", "concrete", 4f, new Color(0.35f, 0.37f, 0.45f), 0.25f);
            kit.grass = Textured("Kit grass", "grass", 3f, new Color(0.7f, 0.85f, 0.6f), 0.05f);
            kit.stone = Textured("Kit rock", "paving", 9f, new Color(0.3f, 0.27f, 0.33f), 0.15f);
            kit.plaster = Textured("Kit plaster", "plaster", 3f, Color.white, 0.1f);
            kit.sky = SkyMaterial();
            kit.font = AssetDatabase.LoadAssetAtPath<Font>("Assets/DuoVerse/Art/Fonts/Rajdhani-Bold.ttf");
            kit.icons = AssetDatabase.LoadAssetAtPath<Font>("Assets/DuoVerse/Art/Fonts/MaterialIcons-Regular.ttf");
            if (kit.font == null || kit.icons == null) throw new FileNotFoundException("Fonts are missing");
            EditorUtility.SetDirty(kit);
            AssetDatabase.SaveAssets();
        }

        static Camera Stage(out Light sun, out DayNightCycle clock, float fogStart, float fogEnd, float hour)
        {
            Material sky = SkyMaterial();
            sun = new GameObject("Sun").AddComponent<Light>();
            sun.type = LightType.Directional;
            sun.shadows = LightShadows.Soft;
            sun.shadowStrength = 0.8f;
            RenderSettings.skybox = sky;
            RenderSettings.sun = sun;
            RenderSettings.ambientMode = AmbientMode.Trilight;
            RenderSettings.fog = true;
            RenderSettings.fogMode = FogMode.Linear;
            RenderSettings.fogStartDistance = fogStart;
            RenderSettings.fogEndDistance = fogEnd;
            clock = sun.gameObject.AddComponent<DayNightCycle>();
            clock.sun = sun; clock.sky = sky; clock.hour = hour; clock.realSecondsPerGameHour = 0;
            clock.horizon = new Color(1f, 0.42f, 0.4f);

            Camera cam = new GameObject("Camera").AddComponent<Camera>();
            cam.tag = "MainCamera";
            cam.farClipPlane = 900f;
            cam.fieldOfView = 55f;
            cam.allowHDR = true;
            cam.gameObject.AddComponent<AudioListener>();
            UniversalAdditionalCameraData extra = cam.GetUniversalAdditionalCameraData();
            extra.renderPostProcessing = true;
            extra.antialiasing = AntialiasingMode.FastApproximateAntialiasing;
            Grade();
            return cam;
        }

        static void CreateHub()
        {
            Scene scene = EditorSceneManager.NewScene(NewSceneSetup.EmptyScene, NewSceneMode.Single);
            Light sun; DayNightCycle clock;
            Camera cam = Stage(out sun, out clock, 70f, 420f, 17.7f);
            clock.sky = DuskSky();
            RenderSettings.skybox = clock.sky;
            clock.horizon = new Color(1f, 0.55f, 0.62f);
            cam.transform.position = new Vector3(0, 2.25f, -7.1f);
            cam.transform.LookAt(new Vector3(0, 1.15f, 0.5f));
            Showroom room = new GameObject("Showroom").AddComponent<Showroom>();
            room.cam = cam;
            clock.brighten = 1.45f;
            new GameObject("Dashboard").AddComponent<Hub>().showroom = room;
            EditorSceneManager.SaveScene(scene, HubPath);
        }

        /// <summary>A painted violet sunset for the dashboard, generated here.</summary>
        static Material DuskSky()
        {
            const int width = 1024, height = 512;
            string image = Folder + "/Dusk.png";
            if (!File.Exists(image))
            {
                var t = new Texture2D(width, height, TextureFormat.RGB24, false);
                var stops = new[] { 0f, 0.46f, 0.5f, 0.53f, 0.58f, 0.68f, 0.82f, 1f };
                var colours = new[]
                {
                    new Color(0.05f, 0.04f, 0.1f), new Color(0.2f, 0.1f, 0.25f), new Color(1f, 0.56f, 0.34f), new Color(0.96f, 0.4f, 0.5f),
                    new Color(0.66f, 0.28f, 0.62f), new Color(0.36f, 0.21f, 0.58f), new Color(0.13f, 0.12f, 0.36f), new Color(0.04f, 0.05f, 0.18f)
                };
                for (int y = 0; y < height; y++)
                    for (int x = 0; x < width; x++)
                    {
                        float v = (y + 0.5f) / height, u = (x + 0.5f) / width;
                        int k = 0;
                        while (k < stops.Length - 2 && v > stops[k + 1]) k++;
                        Color c = Color.Lerp(colours[k], colours[k + 1], Mathf.InverseLerp(stops[k], stops[k + 1], v));
                        // The sun sits straight ahead of the dashboard camera, just above the horizon.
                        float du = (u - 0.264f) * 2f, dv = v - 0.545f;
                        float d = Mathf.Sqrt(du * du + dv * dv);
                        c += new Color(1f, 0.6f, 0.25f) * Mathf.Exp(-d * 18f) * 0.8f;
                        if (d < 0.016f) c = new Color(1f, 0.93f, 0.72f);
                        float cloud = Mathf.PerlinNoise(u * 14f, v * 46f) * Mathf.PerlinNoise(u * 33f + 7f, v * 80f);
                        float band = Mathf.Clamp01(1 - Mathf.Abs(v - 0.63f) / 0.11f);
                        c = Color.Lerp(c, new Color(1f, 0.5f, 0.6f), Mathf.Clamp01((cloud - 0.24f) * 3.2f) * band);
                        t.SetPixel(x, y, c);
                    }
                File.WriteAllBytes(image, t.EncodeToPNG());
                Object.DestroyImmediate(t);
                AssetDatabase.ImportAsset(image);
            }
            string path = Folder + "/Sky dusk.mat";
            Material m = AssetDatabase.LoadAssetAtPath<Material>(path);
            if (m == null)
            {
                m = new Material(Shader.Find("Skybox/Panoramic"));
                AssetDatabase.CreateAsset(m, path);
            }
            m.shader = Shader.Find("Skybox/Panoramic");
            m.SetTexture("_MainTex", AssetDatabase.LoadAssetAtPath<Texture2D>(image));
            m.SetFloat("_Mapping", 1f);
            m.EnableKeyword("_MAPPING_LATITUDE_LONGITUDE_LAYOUT");
            m.SetFloat("_Exposure", 1.1f);
            EditorUtility.SetDirty(m);
            return m;
        }
        static void CreateRace()
        {
            Scene scene = EditorSceneManager.NewScene(NewSceneSetup.EmptyScene, NewSceneMode.Single);
            Light sun; DayNightCycle clock;
            Camera cam = Stage(out sun, out clock, 120f, 600f, 19.4f);
            RaceDirector director = new GameObject("Race").AddComponent<RaceDirector>();
            director.cam = cam; director.sun = sun; director.sky = clock;
            clock.brighten = 2.1f;
            EditorSceneManager.SaveScene(scene, RacePath);
        }
    }
}
