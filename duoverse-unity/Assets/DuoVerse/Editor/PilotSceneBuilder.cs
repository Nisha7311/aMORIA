using System.IO;
using UnityEditor;
using UnityEditor.SceneManagement;
using UnityEngine;
using UnityEngine.Rendering;
using UnityEngine.Rendering.Universal;
using UnityEngine.SceneManagement;

namespace DuoVerse.EditorTools
{
    /// <summary>Creates the pilot scene from code, so no scene file is hand-written.
    /// Uses the art prefabs if present; otherwise clearly named developer proxies.</summary>
    public static class PilotSceneBuilder
    {
        public const string ScenePath = "Assets/DuoVerse/Generated/ThanjavurPilot.unity";
        const string Folder = "Assets/DuoVerse/Generated";
        public const string CharacterPrefab = "Assets/DuoVerse/Art/Character.prefab";
        public const string MotorcyclePrefab = "Assets/DuoVerse/Art/Motorcycle.prefab";

        [MenuItem("DuoVerse/Create pilot scene")]
        public static void Create()
        {
            Directory.CreateDirectory(Folder);
            AssetDatabase.Refresh();
            Scene scene = EditorSceneManager.NewScene(NewSceneSetup.EmptyScene, NewSceneMode.Single);
            SetUpPipeline();

            Light sun = new GameObject("Sun").AddComponent<Light>();
            sun.type = LightType.Directional;
            sun.shadows = LightShadows.Soft;
            RenderSettings.ambientMode = AmbientMode.Flat;
            RenderSettings.fog = true;
            RenderSettings.fogMode = FogMode.Linear;
            RenderSettings.fogStartDistance = 150f;
            RenderSettings.fogEndDistance = 450f;
            sun.gameObject.AddComponent<DayNightCycle>().sun = sun;

            WorldBuilder world = new GameObject("World").AddComponent<WorldBuilder>();
            world.data = AssetDatabase.LoadAssetAtPath<TextAsset>("Assets/Resources/Geo/thanjavur_pilot.json");
            if (world.data == null) throw new FileNotFoundException("Pilot map data is missing");
            world.ground = Mat("Ground", new Color(0.55f, 0.47f, 0.36f));
            world.road = Mat("Road", new Color(0.18f, 0.18f, 0.19f));
            world.wall = Mat("Wall", new Color(0.82f, 0.74f, 0.62f));
            world.roof = Mat("Roof", new Color(0.55f, 0.35f, 0.28f));
            world.water = Mat("Water", new Color(0.18f, 0.35f, 0.38f));
            world.landmarkStone = Mat("Granite", new Color(0.66f, 0.55f, 0.42f));

            Camera cam = new GameObject("Camera").AddComponent<Camera>();
            cam.tag = "MainCamera";
            cam.farClipPlane = 600f;
            cam.gameObject.AddComponent<AudioListener>();
            OrbitCamera orbit = cam.gameObject.AddComponent<OrbitCamera>();

            GameObject person = Prefab(CharacterPrefab);
            if (person == null) person = Proxy("DEV_PROXY character (not final art)", PrimitiveType.Capsule, new Vector3(0.6f, 0.9f, 0.6f), 0.9f);
            CharacterController cc = person.GetComponent<CharacterController>();
            if (cc == null) cc = person.AddComponent<CharacterController>();
            cc.height = 1.75f; cc.radius = 0.3f; cc.center = new Vector3(0, 0.9f, 0);
            ThirdPersonCharacter walker = person.AddComponent<ThirdPersonCharacter>();
            walker.cameraTransform = cam.transform;
            walker.animator = person.GetComponentInChildren<Animator>();

            GameObject bikeObject = Prefab(MotorcyclePrefab);
            if (bikeObject == null) bikeObject = Proxy("DEV_PROXY motorcycle (not final art)", PrimitiveType.Cube, new Vector3(0.35f, 0.7f, 1.8f), 0.55f);
            BoxCollider box = bikeObject.GetComponent<BoxCollider>();
            if (box == null) box = bikeObject.AddComponent<BoxCollider>();
            box.center = new Vector3(0, 0.5f, 0); box.size = new Vector3(0.45f, 1f, 1.9f);
            MotorcycleController bike = bikeObject.AddComponent<MotorcycleController>();
            bikeObject.GetComponent<Rigidbody>().mass = 180f;
            bike.visual = bikeObject.transform.childCount > 0 ? bikeObject.transform.GetChild(0) : null;
            Transform seat = new GameObject("Seat").transform;
            seat.SetParent(bikeObject.transform, false);
            seat.localPosition = new Vector3(0, 0.75f, -0.2f);

            orbit.target = person.transform;
            GameObject systems = new GameObject("Systems");
            PilotBootstrap boot = systems.AddComponent<PilotBootstrap>();
            boot.world = world; boot.character = person.transform; boot.motorcycle = bikeObject.transform;
            RideInteraction ride = systems.AddComponent<RideInteraction>();
            ride.rider = walker; ride.bike = bike; ride.view = orbit; ride.seat = seat;
            new GameObject("Touch controls").AddComponent<TouchControls>();

            EditorSceneManager.SaveScene(scene, ScenePath);
            EditorBuildSettings.scenes = new[] { new EditorBuildSettingsScene(ScenePath, true) };
            AssetDatabase.SaveAssets();
        }

        static void SetUpPipeline()
        {
            string path = Folder + "/UrpAsset.asset";
            UniversalRenderPipelineAsset asset = AssetDatabase.LoadAssetAtPath<UniversalRenderPipelineAsset>(path);
            if (asset == null)
            {
                UniversalRendererData renderer = ScriptableObject.CreateInstance<UniversalRendererData>();
                AssetDatabase.CreateAsset(renderer, Folder + "/UrpRenderer.asset");
                ResourceReloader.ReloadAllNullIn(renderer, UniversalRenderPipelineAsset.packagePath);
                asset = UniversalRenderPipelineAsset.Create(renderer);
                asset.shadowDistance = 60f;
                AssetDatabase.CreateAsset(asset, path);
            }
            GraphicsSettings.defaultRenderPipeline = asset;
            QualitySettings.renderPipeline = asset;
        }

        static Material Mat(string name, Color color)
        {
            string path = Folder + "/" + name + ".mat";
            Material m = AssetDatabase.LoadAssetAtPath<Material>(path);
            if (m != null) return m;
            m = new Material(Shader.Find("Universal Render Pipeline/Lit"));
            m.SetColor("_BaseColor", color);
            m.SetFloat("_Smoothness", 0.1f);
            AssetDatabase.CreateAsset(m, path);
            return m;
        }

        static GameObject Prefab(string path)
        {
            GameObject p = AssetDatabase.LoadAssetAtPath<GameObject>(path);
            return p == null ? null : (GameObject)PrefabUtility.InstantiatePrefab(p);
        }

        static GameObject Proxy(string name, PrimitiveType type, Vector3 scale, float lift)
        {
            GameObject root = new GameObject(name);
            GameObject shape = GameObject.CreatePrimitive(type);
            Object.DestroyImmediate(shape.GetComponent<Collider>());
            shape.transform.SetParent(root.transform, false);
            shape.transform.localScale = scale;
            shape.transform.localPosition = new Vector3(0, lift, 0);
            shape.GetComponent<Renderer>().sharedMaterial = Mat("Proxy", new Color(0.9f, 0.2f, 0.6f));
            return root;
        }
    }
}
