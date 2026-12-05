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

        /// <summary>A violet sunset for the dashboard.</summary>
        static Material DuskSky()
        {
            string path = Folder + "/Sky dusk.mat";
            Material m = AssetDatabase.LoadAssetAtPath<Material>(path);
            if (m == null)
            {
                m = new Material(Shader.Find("Skybox/Procedural"));
                AssetDatabase.CreateAsset(m, path);
            }
            m.SetFloat("_SunSize", 0.06f);
            m.SetColor("_SkyTint", new Color(0.75f, 0.35f, 0.85f));
            m.SetColor("_GroundColor", new Color(0.2f, 0.13f, 0.32f));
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
