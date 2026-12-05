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
        const string Textures = "Assets/DuoVerse/Art/Textures/";

        [MenuItem("DuoVerse/Create pilot scene")]
        public static void Create()
        {
            Directory.CreateDirectory(Folder);
            AssetDatabase.Refresh();
            Scene scene = EditorSceneManager.NewScene(NewSceneSetup.EmptyScene, NewSceneMode.Single);
            SetUpPipeline();

            Material sky = SkyMaterial();
            Light sun = new GameObject("Sun").AddComponent<Light>();
            sun.type = LightType.Directional;
            sun.shadows = LightShadows.Soft;
            sun.shadowStrength = 0.85f;
            RenderSettings.skybox = sky;
            RenderSettings.sun = sun;
            RenderSettings.ambientMode = AmbientMode.Trilight;
            RenderSettings.fog = true;
            RenderSettings.fogMode = FogMode.Linear;
            RenderSettings.fogStartDistance = 240f;
            RenderSettings.fogEndDistance = 780f;
            DayNightCycle clock = sun.gameObject.AddComponent<DayNightCycle>();
            clock.sun = sun;
            clock.sky = sky;

            WorldBuilder world = new GameObject("World").AddComponent<WorldBuilder>();
            world.data = Text("Assets/Resources/Geo/thanjavur_pilot.json");
            world.terrainData = AssetDatabase.LoadAssetAtPath<TextAsset>("Assets/Resources/Geo/thanjavur_terrain.json");
            if (world.terrainData == null) Debug.LogWarning("No elevation file: the pilot ground will be flat");
            world.ground = Textured("Ground", "ground", 5f, new Color(0.86f, 0.8f, 0.74f), 0.05f);
            world.road = Textured("Road", "road", 4f, new Color(1.05f, 1.03f, 1f), 0.16f);
            world.wall = Textured("Wall", "plaster", 3f, new Color(0.9f, 0.8f, 0.66f), 0.1f);
            world.wallVariants = new[]
            {
                world.wall,
                Textured("Wall white", "plaster", 3f, new Color(0.94f, 0.93f, 0.88f), 0.1f),
                Textured("Wall blue", "plaster", 3f, new Color(0.6f, 0.77f, 0.82f), 0.1f),
                Textured("Wall ochre", "plaster", 3f, new Color(0.93f, 0.7f, 0.36f), 0.1f),
                Textured("Wall rose", "plaster", 3f, new Color(0.9f, 0.66f, 0.6f), 0.1f),
                Textured("Wall green", "plaster", 3f, new Color(0.68f, 0.82f, 0.6f), 0.1f)
            };
            world.roof = Textured("Roof", "concrete", 4f, new Color(0.68f, 0.52f, 0.44f), 0.08f);
            world.water = Textured("Water", "plaster", 9f, new Color(0.07f, 0.17f, 0.15f), 0.92f, 0.12f);
            world.landmarkStone = Textured("Temple stone", "stone", 3.4f, new Color(0.98f, 0.92f, 0.86f), 0.12f);
            world.paving = Textured("Paving", "paving", 3f, new Color(0.95f, 0.84f, 0.72f), 0.12f);
            world.grass = Textured("Grass", "grass", 3f, new Color(0.88f, 0.95f, 0.75f), 0.05f);
            world.trim = Textured("Trim", "plaster", 2f, new Color(0.98f, 0.96f, 0.9f), 0.15f);
            world.plinth = Textured("Plinth", "concrete", 2f, new Color(0.42f, 0.36f, 0.32f), 0.12f);
            world.door = Textured("Door wood", "wood", 1.4f, new Color(0.85f, 0.7f, 0.6f), 0.3f);
            world.glass = Mat("Window glass", new Color(0.07f, 0.11f, 0.13f), 0.9f, 0.35f);
            world.gold = Mat("Gilt", new Color(0.95f, 0.72f, 0.26f), 0.72f, 0.95f);
            world.niche = Mat("Niche shadow", new Color(0.13f, 0.09f, 0.06f), 0.05f);

            Vegetation trees = world.gameObject.AddComponent<Vegetation>();
            trees.trunk = Textured("Trunk", "wood", 0.9f, new Color(0.62f, 0.62f, 0.58f), 0.05f);
            trees.leaf = Textured("Palm leaf", "grass", 1.2f, new Color(0.72f, 0.95f, 0.55f), 0.18f);
            trees.canopy = Textured("Tree leaf", "grass", 0.8f, new Color(0.55f, 0.76f, 0.42f), 0.12f);

            Camera cam = new GameObject("Camera").AddComponent<Camera>();
            cam.tag = "MainCamera";
            cam.farClipPlane = 800f;
            cam.fieldOfView = 62f;
            cam.allowHDR = true;
            cam.gameObject.AddComponent<AudioListener>();
            UniversalAdditionalCameraData extra = cam.GetUniversalAdditionalCameraData();
            extra.renderPostProcessing = true;
            extra.antialiasing = AntialiasingMode.FastApproximateAntialiasing;
            OrbitCamera orbit = cam.gameObject.AddComponent<OrbitCamera>();
            Grade();

            GameObject person = new GameObject("Player");
            CharacterController cc = person.AddComponent<CharacterController>();
            cc.height = 1.75f; cc.radius = 0.28f; cc.center = new Vector3(0, 0.9f, 0);
            HumanoidBody look = person.AddComponent<HumanoidBody>();
            look.skin = Mat("Skin", new Color(0.55f, 0.36f, 0.25f), 0.3f);
            look.hair = Mat("Hair", new Color(0.04f, 0.03f, 0.025f), 0.35f);
            look.shirt = Textured("Shirt", "plaster", 0.5f, new Color(0.13f, 0.29f, 0.5f), 0.12f);
            look.veshti = Textured("Veshti", "plaster", 0.5f, new Color(0.96f, 0.94f, 0.88f), 0.1f);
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
            model.paint = Mat("Bike paint", new Color(0.55f, 0.04f, 0.05f), 0.82f, 0.45f);
            model.rubber = Mat("Rubber", new Color(0.025f, 0.025f, 0.028f), 0.15f);
            model.metal = Mat("Metal", new Color(0.62f, 0.63f, 0.65f), 0.7f, 0.92f);
            model.seatCover = Mat("Seat cover", new Color(0.05f, 0.035f, 0.03f), 0.3f);
            model.lamp = Mat("Lamp", new Color(0.92f, 0.92f, 0.86f), 0.9f);
            model.tailLamp = Glow("Brake glow", new Color(1f, 0.04f, 0.02f), 3f);
            Transform seat = new GameObject("Seat").transform;
            seat.SetParent(bikeObject.transform, false);
            seat.localPosition = new Vector3(0, 0.72f, -0.24f);

            orbit.target = person.transform;
            GameObject systems = new GameObject("Systems");
            PilotBootstrap boot = systems.AddComponent<PilotBootstrap>();
            boot.world = world; boot.vegetation = trees; boot.character = person.transform; boot.motorcycle = bikeObject.transform;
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
            string rendererPath = Folder + "/UrpRenderer.asset";
            UniversalRenderPipelineAsset asset = AssetDatabase.LoadAssetAtPath<UniversalRenderPipelineAsset>(path);
            if (asset == null)
            {
                UniversalRendererData created = ScriptableObject.CreateInstance<UniversalRendererData>();
                AssetDatabase.CreateAsset(created, rendererPath);
                ResourceReloader.ReloadAllNullIn(created, UniversalRenderPipelineAsset.packagePath);
                asset = UniversalRenderPipelineAsset.Create(created);
                AssetDatabase.CreateAsset(asset, path);
            }
            UniversalRendererData renderer = AssetDatabase.LoadAssetAtPath<UniversalRendererData>(rendererPath);
            if (renderer.postProcessData == null)
                renderer.postProcessData = AssetDatabase.LoadAssetAtPath<PostProcessData>(UniversalRenderPipelineAsset.packagePath + "/Runtime/Data/PostProcessData.asset");
            EditorUtility.SetDirty(renderer);
            asset.supportsHDR = true;
            asset.shadowDistance = 90f;
            asset.shadowCascadeCount = 2;
            asset.mainLightShadowmapResolution = 2048;
            EditorUtility.SetDirty(asset);
            GraphicsSettings.defaultRenderPipeline = asset;
            QualitySettings.renderPipeline = asset;
        }

        /// <summary>Filmic tone mapping with restrained glow, colour and vignette.</summary>
        static void Grade()
        {
            string path = Folder + "/Grade.asset";
            AssetDatabase.DeleteAsset(path);
            VolumeProfile profile = ScriptableObject.CreateInstance<VolumeProfile>();
            AssetDatabase.CreateAsset(profile, path);
            Effect<Tonemapping>(profile).mode.Override(TonemappingMode.ACES);
            Bloom bloom = Effect<Bloom>(profile);
            bloom.threshold.Override(1.1f); bloom.intensity.Override(0.22f);
            ColorAdjustments colour = Effect<ColorAdjustments>(profile);
            colour.postExposure.Override(0.4f); colour.contrast.Override(5f); colour.saturation.Override(4f);
            Vignette edge = Effect<Vignette>(profile);
            edge.intensity.Override(0.2f); edge.smoothness.Override(0.5f);
            EditorUtility.SetDirty(profile);
            Volume volume = new GameObject("Grade").AddComponent<Volume>();
            volume.isGlobal = true;
            volume.sharedProfile = profile;
        }

        static T Effect<T>(VolumeProfile profile) where T : VolumeComponent
        {
            T c = profile.Add<T>(false);
            c.name = typeof(T).Name;
            AssetDatabase.AddObjectToAsset(c, profile);
            return c;
        }

        static Material SkyMaterial()
        {
            string path = Folder + "/Sky.mat";
            Material m = AssetDatabase.LoadAssetAtPath<Material>(path);
            if (m == null)
            {
                m = new Material(Shader.Find("Skybox/Procedural"));
                AssetDatabase.CreateAsset(m, path);
            }
            m.SetFloat("_SunSize", 0.035f);
            m.SetFloat("_AtmosphereThickness", 0.9f);
            m.SetColor("_SkyTint", new Color(0.62f, 0.6f, 0.58f));
            m.SetColor("_GroundColor", new Color(0.55f, 0.5f, 0.42f));
            m.SetFloat("_Exposure", 1.15f);
            EditorUtility.SetDirty(m);
            return m;
        }

        static Texture2D Map(string file, bool normal)
        {
            string path = Textures + file;
            TextureImporter importer = (TextureImporter)AssetImporter.GetAtPath(path);
            if (importer == null) throw new FileNotFoundException("Texture is missing: " + path);
            TextureImporterType wanted = normal ? TextureImporterType.NormalMap : TextureImporterType.Default;
            if (importer.textureType != wanted || importer.anisoLevel != 4 || importer.maxTextureSize != 1024)
            {
                importer.textureType = wanted;
                importer.maxTextureSize = 1024;
                importer.anisoLevel = 4;
                importer.wrapMode = TextureWrapMode.Repeat;
                importer.mipmapEnabled = true;
                importer.SaveAndReimport();
            }
            return AssetDatabase.LoadAssetAtPath<Texture2D>(path);
        }

        /// <summary>Texture coordinates in the meshes are metres; this sets the metres one
        /// repeat of the texture covers.</summary>
        static Material Textured(string name, string texture, float metres, Color tint, float smoothness, float relief = 1f)
        {
            Material m = Mat(name, tint, smoothness);
            Texture2D color = Map(texture + "_color.jpg", false), normal = Map(texture + "_normal.jpg", true);
            m.SetTexture("_BaseMap", color);
            m.SetTexture("_BumpMap", normal);
            m.SetFloat("_BumpScale", relief);
            m.EnableKeyword("_NORMALMAP");
            m.SetTextureScale("_BaseMap", Vector2.one / metres);
            EditorUtility.SetDirty(m);
            return m;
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
