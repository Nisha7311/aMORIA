using System.IO;
using UnityEditor;
using UnityEditor.SceneManagement;
using UnityEngine;

namespace DuoVerse.EditorTools
{
    /// <summary>Renders the built world from fixed viewpoints on the computer, so the
    /// look can be checked before an APK is made. The scene is not saved.</summary>
    public static class Screenshots
    {
        [MenuItem("DuoVerse/Capture screenshots")]
        public static void Capture()
        {
            PilotSceneBuilder.Create();
            EditorSceneManager.OpenScene(PilotSceneBuilder.ScenePath);
            WorldBuilder world = Object.FindFirstObjectByType<WorldBuilder>();
            world.Build();
            world.GetComponent<Vegetation>().Build();
            DayNightCycle clock = Object.FindFirstObjectByType<DayNightCycle>();

            float x = world.Pilot.spawn_x, z = world.Pilot.spawn_z;
            Vector3 spawn = new Vector3(x, world.Terrain.Sample(x, z) + 0.06f, z);
            ThirdPersonCharacter walker = Object.FindFirstObjectByType<ThirdPersonCharacter>();
            walker.transform.position = spawn;
            walker.transform.rotation = Quaternion.Euler(0, -90, 0);
            walker.GetComponent<HumanoidBody>().Assemble();
            MotorcycleModel bike = Object.FindFirstObjectByType<MotorcycleModel>();
            bike.transform.position = spawn + new Vector3(-1.8f, 0, 1.3f);
            bike.transform.rotation = Quaternion.Euler(0, -60, 0);
            bike.Assemble();

            Camera cam = Camera.main;
            float g = world.Terrain.Sample(-65, -27);
            Directory.CreateDirectory("Builds/shots");
            clock.hour = 9.5f;
            Shot(clock, cam, "1_player", spawn + new Vector3(4.6f, 2.3f, -0.8f), spawn + new Vector3(-1f, 1.1f, 0.4f));
            Shot(clock, cam, "2_temple", new Vector3(75, g + 14, -62), new Vector3(-68, g + 30, -30));
            Shot(clock, cam, "3_aerial", new Vector3(180, g + 110, -220), new Vector3(-50, g + 12, -20));
            Shot(clock, cam, "4_street", spawn + new Vector3(32, 3.2f, 3), spawn + new Vector3(-30, 4f, 0));
            clock.hour = 17.4f;
            Shot(clock, cam, "5_evening", new Vector3(45, g + 8, -95), new Vector3(-68, g + 28, -30));
        }

        static void Shot(DayNightCycle clock, Camera cam, string name, Vector3 from, Vector3 at)
        {
            clock.Apply();
            DynamicGI.UpdateEnvironment();
            cam.transform.position = from;
            cam.transform.LookAt(at);
            RenderTexture target = new RenderTexture(1280, 720, 24, RenderTextureFormat.ARGB32);
            cam.targetTexture = target;
            cam.Render();
            cam.Render();
            RenderTexture.active = target;
            Texture2D image = new Texture2D(1280, 720, TextureFormat.RGB24, false);
            image.ReadPixels(new Rect(0, 0, 1280, 720), 0, 0);
            image.Apply();
            File.WriteAllBytes("Builds/shots/" + name + ".png", image.EncodeToPNG());
            RenderTexture.active = null;
            cam.targetTexture = null;
            Object.DestroyImmediate(target);
            Object.DestroyImmediate(image);
        }
    }
}
