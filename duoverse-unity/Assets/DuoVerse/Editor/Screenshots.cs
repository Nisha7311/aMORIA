using System.IO;
using DuoVerse.Core.Racing;
using UnityEditor;
using UnityEditor.SceneManagement;
using UnityEngine;

namespace DuoVerse.EditorTools
{
    /// <summary>Renders the dashboard, garage and a race on the computer, so screens can
    /// be checked before an APK is made. Scenes are not saved.</summary>
    public static class Screenshots
    {
        const int W = 1600, H = 900;

        [MenuItem("DuoVerse/Capture screenshots")]
        public static void Capture()
        {
            BuildAndroid.OnlineConfig();
            PilotSceneBuilder.Create();
            Directory.CreateDirectory("Builds/shots");
            Dashboard("Home", "1_home");
            Dashboard("Garage", "2_garage");
            Dashboard("Races", "3_races");
            Dashboard("Multiplayer", "5_multiplayer");
            Dashboard("Settings", "6_settings");
            Race(Mode.Circuit, "4_race");
        }

        static void Dashboard(string screen, string file)
        {
            EditorSceneManager.OpenScene(PilotSceneBuilder.HubPath);
            Object.FindFirstObjectByType<DayNightCycle>().Apply();
            Hub hub = Object.FindFirstObjectByType<Hub>();
            hub.Assemble(screen);
            hub.showroom.Frame(true);
            Shot(file, hub.GetComponent<Canvas>());
        }

        static void Race(Mode mode, string file)
        {
            EditorSceneManager.OpenScene(PilotSceneBuilder.RacePath);
            RaceDirector director = Object.FindFirstObjectByType<RaceDirector>();
            director.Assemble(new RaceRequest { Mode = mode, Points = new int[8] });
            Shot(file, GameObject.Find("Race HUD").GetComponent<Canvas>());
        }

        static void Shot(string name, Canvas canvas)
        {
            Camera cam = Camera.main;
            DynamicGI.UpdateEnvironment();
            RenderTexture target = new RenderTexture(W, H, 24, RenderTextureFormat.ARGB32);
            cam.targetTexture = target;
            canvas.renderMode = RenderMode.ScreenSpaceCamera;
            canvas.worldCamera = cam;
            canvas.planeDistance = 0.5f;
            Canvas.ForceUpdateCanvases();
            cam.Render();
            Canvas.ForceUpdateCanvases();
            cam.Render();
            RenderTexture.active = target;
            Texture2D image = new Texture2D(W, H, TextureFormat.RGB24, false);
            image.ReadPixels(new Rect(0, 0, W, H), 0, 0);
            image.Apply();
            File.WriteAllBytes("Builds/shots/" + name + ".png", image.EncodeToPNG());
            RenderTexture.active = null;
            cam.targetTexture = null;
            Object.DestroyImmediate(target);
            Object.DestroyImmediate(image);
        }
    }
}
