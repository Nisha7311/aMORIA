using System;
using System.IO;
using DuoVerse.Core.Racing;
using UnityEngine;
using UnityEngine.Rendering;
using UnityEngine.Rendering.Universal;
using UnityEngine.SceneManagement;

namespace DuoVerse
{
    public class RaceRequest
    {
        public Mode Mode = Mode.Street;
        public bool Couple, Online;
        public int Round;
        public int[] Points;
    }

    /// <summary>The single saved career, shared by every scene. Saved as JSON with a
    /// backup copy, and never replaced by a blank one while a readable file exists.</summary>
    public static class GameState
    {
        public const string HubScene = "Hub", RaceScene = "Race", WorldScene = "ThanjavurPilot";

        static Career career;
        public static RaceRequest Request = new RaceRequest();
        public static string HubScreen = "Home";

        static string File_ { get { return Path.Combine(Application.persistentDataPath, "career.json"); } }

        public static Career Career
        {
            get
            {
                if (career == null)
                {
                    SaveData data = Read(File_) ?? Read(File_ + ".bak");
                    if (data == null && File.Exists(File_)) File.Copy(File_, File_ + ".unreadable", true);
                    career = new Career(data, DateTime.Now);
                    AmoriaBridge.Apply(career);
                    Apply();
                }
                return career;
            }
        }

        static SaveData Read(string path)
        {
            try
            {
                if (!File.Exists(path)) return null;
                SaveData d = JsonUtility.FromJson<SaveData>(File.ReadAllText(path));
                return d != null && d.version >= 1 && d.garage != null ? d : null;
            }
            catch (Exception e) { Debug.LogWarning("Save not readable: " + e.Message); return null; }
        }

        public static void Save()
        {
            if (career == null || !Application.isPlaying) return;
            try
            {
                string temp = File_ + ".tmp";
                File.WriteAllText(temp, JsonUtility.ToJson(career.Data));
                if (File.Exists(File_)) File.Copy(File_, File_ + ".bak", true);
                File.Copy(temp, File_, true);
                File.Delete(temp);
            }
            catch (Exception e) { Debug.LogError("Saving failed: " + e.Message); }
        }

        public static float Effects { get { return career == null ? 0.9f : career.Data.settings.effects; } }

        /// <summary>Applies the graphics setting: 0 smooth, 1 balanced, 2 detailed.</summary>
        public static void Apply()
        {
            if (!Application.isPlaying) return;
            Application.targetFrameRate = 30;
            Screen.sleepTimeout = SleepTimeout.NeverSleep;
            var pipeline = GraphicsSettings.currentRenderPipeline as UniversalRenderPipelineAsset;
            if (pipeline == null || career == null) return;
            int q = career.Data.settings.quality;
            pipeline.renderScale = q == 0 ? 0.65f : q == 1 ? 0.85f : 1f;
            pipeline.shadowDistance = q == 0 ? 0f : q == 1 ? 55f : 90f;
        }

        /// <summary>Null when the race has started loading, otherwise why it cannot.</summary>
        public static string StartRace(Mode mode, bool couple = false)
        {
            if (mode == Mode.FreeRoam) { Go(WorldScene); return null; }
            ModeRule rule = Rules.For(mode);
            if (!Career.SpendEnergy(rule.Energy, DateTime.Now)) return "Not enough energy: " + rule.Energy + " needed";
            Request = new RaceRequest { Mode = mode, Couple = couple, Points = new int[8] };
            Save();
            Go(RaceScene);
            return null;
        }

        /// <summary>A two-phone race. Both build the same track from the shared seed.</summary>
        public static void StartOnlineRace(Mode mode, int seed)
        {
            Request = new RaceRequest { Mode = mode, Online = true, Round = seed % 60, Points = new int[8] };
            Go(RaceScene);
        }

        public static void Go(string scene)
        {
            Time.timeScale = 1f;
            PlayerInput.Reset();
            Save();
            SceneManager.LoadScene(scene);
        }
    }
}
