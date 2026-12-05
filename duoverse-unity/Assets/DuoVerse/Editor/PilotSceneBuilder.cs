using System.IO;
using UnityEditor;
using UnityEditor.SceneManagement;
using UnityEngine;
using UnityEngine.Rendering;
using UnityEngine.Rendering.Universal;
using UnityEngine.SceneManagement;

namespace DuoVerse.EditorTools
{
    /// <summary>Creates the pilot scene from code, so no scene file is hand-written.</summary>
    public static class PilotSceneBuilder
    {
        public const string ScenePath = "Assets/DuoVerse/Generated/ThanjavurPilot.unity";
        const string Folder = "Assets/DuoVerse/Generated";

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
            RenderSettings.fogEndDistance = 520f;
            sun.gameObject.AddComponent<DayNightCycle>().sun = sun;

            WorldBuilder world = new GameObject("World").AddComponent<WorldBuilder>();
            world.data = Text("Assets/Resources/Geo/thanjavur_pilot.json");
            world.terrainData = AssetDatabase.LoadAssetAtPath<TextAsset>("Assets/Resources/Geo/thanjavur_terrain.json");
            if (world.terrainData == null) Debug.LogWarning("No elevation file: the pilot ground will be flat");
            world.ground = Mat("Ground", new Color(0.52f, 0.43f, 0.31f));
            world.road = Mat("Road", new Color(0.17f, 0.17f, 0.18f));
            world.wall = Mat("Wall", new Color(0.82f, 0.74f, 0.62f));
            world.wallVariants = new[]
            {
                world.wall,
                Mat("Wall white", new Color(0.86f, 0.85f, 0.8f)),
                Mat("Wall blue", new Color(0.55f, 0.7f, 0.74f)),
                Mat("Wall ochre", new Color(0.8f, 0.6f, 0.33f)),
                Mat("Wall rose", new Color(0.8f, 0.6f, 0.56f)),
                Mat("Wall green", new Color(0.62f, 0.72f, 0.55f))
            };
            world.roof = Mat("Roof", new Color(0.56f, 0.38f, 0.3f));
            world.water = Mat("Water", new Color(0.13f, 0.29f, 0.3f), 0.85f);
            world.landmarkStone = Mat("Granite", new Color(0.66f, 0.52f, 0.37f), 0.2f);

            Vegetation palms = world.gameObject.AddComponent<Vegetation>();
            palms.trunk = Mat("Palm trunk", new Color(0.38f, 0.3f, 0.22f));
            palms.leaf = Mat("Palm leaf", new Color(0.2f, 0.4f, 0.13f));

            Camera cam = new GameObject("Camera").AddComponent<Camera>();
            cam.tag = "MainCamera";
            cam.farClipPlane = 700f;
            cam.gameObject.AddComponent<AudioListener>();
            OrbitCamera orbit = cam.gameObject.AddComponent<OrbitCamera>();

            GameObject person = new GameObject("Player");
            CharacterController cc = person.AddComponent<CharacterController>();
            cc.height = 1.75f; cc.radius = 0.28f; cc.center = new Vector3(0, 0.9f, 0);
            HumanoidBody look = person.AddComponent<HumanoidBody>();
            look.skin = Mat("Skin", new Color(0.55f, 0.36f, 0.25f), 0.3f);
            look.hair = Mat("Hair", new Color(0.04f, 0.03f, 0.025f), 0.35f);
            look.shirt = Mat("Shirt", new Color(0.12f, 0.27f, 0.45f));
            look.veshti = Mat("Veshti", new Color(0.9f, 0.88f, 0.82f));
            look.border = Mat("Veshti border", new Color(0.72f, 0.55f, 0.18f), 0.4f);
            look.footwear = Mat("Leather", new Color(0.2f, 0.11f, 0.06f), 0.25f);
            ThirdPersonCharacter walker = person.AddComponent<ThirdPersonCharacter>();
            walker.cameraTransform = cam.transform;
            walker.look = look;

            GameObject bikeObject = new GameObject("Motorcycle");
            PhysicsMaterial slick = Slick();
            Wheel(bikeObject, 0.64f, slick);
            Wheel(bikeObject, -0.64f, slick);
            BoxCollider box = bikeObject.AddComponent<BoxCollider>();
            box.center = new Vector3(0, 0.75f, 0); box.size = new Vector3(0.45f, 0.6f, 1.8f);
            box.sharedMaterial = slick;
            MotorcycleController bike = bikeObject.AddComponent<MotorcycleController>();
            bikeObject.GetComponent<Rigidbody>().mass = 180f;
            MotorcycleModel model = bikeObject.AddComponent<MotorcycleModel>();
            model.paint = Mat("Bike paint", new Color(0.55f, 0.04f, 0.05f), 0.75f, 0.35f);
            model.rubber = Mat("Rubber", new Color(0.025f, 0.025f, 0.028f), 0.15f);
            model.metal = Mat("Metal", new Color(0.62f, 0.63f, 0.65f), 0.65f, 0.9f);
            model.seatCover = Mat("Seat cover", new Color(0.05f, 0.035f, 0.03f), 0.3f);
            model.lamp = Mat("Lamp", new Color(0.92f, 0.92f, 0.86f), 0.9f);
            model.tailLamp = Glow("Brake glow", new Color(1f, 0.04f, 0.02f), 3f);
            Transform seat = new GameObject("Seat").transform;
            seat.SetParent(bikeObject.transform, false);
            seat.localPosition = new Vector3(0, 0.72f, -0.24f);

            orbit.target = person.transform;
            GameObject systems = new GameObject("Systems");
            PilotBootstrap boot = systems.AddComponent<PilotBootstrap>();
            boot.world = world; boot.vegetation = palms; boot.character = person.transform; boot.motorcycle = bikeObject.transform;
            RideInteraction ride = systems.AddComponent<RideInteraction>();
            ride.rider = walker; ride.bike = bike; ride.view = orbit; ride.seat = seat;
            systems.AddComponent<SoundScape>().motorcycle = bike;
            new GameObject("Touch controls").AddComponent<TouchControls>();

            EditorSceneManager.SaveScene(scene, ScenePath);
            EditorBuildSettings.scenes = new[] { new EditorBuildSettingsScene(ScenePath, true) };
            AssetDatabase.SaveAssets();
        }

        static TextAsset Text(string path)
        {
            TextAsset t = AssetDatabase.LoadAssetAtPath<TextAsset>(path);
            if (t == null) throw new FileNotFoundException("Pilot map data is missing: " + path);
            return t;
        }

        static void Wheel(GameObject bike, float z, PhysicsMaterial material)
        {
            SphereCollider c = bike.AddComponent<SphereCollider>();
            c.center = new Vector3(0, 0.31f, z);
            c.radius = 0.31f;
            c.sharedMaterial = material;
        }

        /// <summary>The controller sets velocity itself, so the colliders must not drag.</summary>
        static PhysicsMaterial Slick()
        {
            string path = Folder + "/Slick.physicMaterial";
            PhysicsMaterial m = AssetDatabase.LoadAssetAtPath<PhysicsMaterial>(path);
            if (m != null) return m;
            m = new PhysicsMaterial("Slick") { dynamicFriction = 0, staticFriction = 0, frictionCombine = PhysicsMaterialCombine.Minimum };
            AssetDatabase.CreateAsset(m, path);
            return m;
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

        static Material Mat(string name, Color color, float smoothness = 0.1f, float metallic = 0f)
        {
            string path = Folder + "/" + name + ".mat";
            Material m = AssetDatabase.LoadAssetAtPath<Material>(path);
            if (m == null)
            {
                m = new Material(Shader.Find("Universal Render Pipeline/Lit"));
                AssetDatabase.CreateAsset(m, path);
            }
            m.SetColor("_BaseColor", color);
            m.SetFloat("_Smoothness", smoothness);
            m.SetFloat("_Metallic", metallic);
            EditorUtility.SetDirty(m);
            return m;
        }

        static Material Glow(string name, Color color, float strength)
        {
            Material m = Mat(name, color);
            m.EnableKeyword("_EMISSION");
            m.globalIlluminationFlags = MaterialGlobalIlluminationFlags.RealtimeEmissive;
            m.SetColor("_EmissionColor", color * strength);
            return m;
        }
    }
}
