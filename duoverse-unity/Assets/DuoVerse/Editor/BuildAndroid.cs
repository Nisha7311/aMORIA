using System;
using UnityEditor;
using UnityEditor.Build;
using UnityEditor.Build.Reporting;
using UnityEngine;

namespace DuoVerse.EditorTools
{
    /// <summary>Developer test APK with its own application ID, so it cannot replace Amoria.</summary>
    public static class BuildAndroid
    {
        [MenuItem("DuoVerse/Build developer test APK")]
        public static void Apk()
        {
            Prepare();
            BuildReport report = BuildPipeline.BuildPlayer(new BuildPlayerOptions
            {
                scenes = PilotSceneBuilder.AllScenes,
                locationPathName = "Builds/DuoVerse-devtest-0.5.0.apk",
                target = BuildTarget.Android,
                options = BuildOptions.Development
            });
            if (report.summary.result != BuildResult.Succeeded)
                throw new Exception("Build failed: " + report.summary.result);
        }

        /// <summary>Copies the public Supabase address and publishable key from the
        /// untracked local.properties into the app. Any other kind of key is refused.</summary>
        public static void OnlineConfig()
        {
            const string target = "Assets/Resources/online.json";
            var values = new System.Collections.Generic.Dictionary<string, string>();
            if (System.IO.File.Exists("../local.properties"))
                foreach (string line in System.IO.File.ReadAllLines("../local.properties"))
                {
                    int at = line.IndexOf('=');
                    if (at > 0) values[line.Substring(0, at).Trim()] = line.Substring(at + 1).Trim().Replace("\\:", ":");
                }
            string url, key;
            if (!values.TryGetValue("SUPABASE_URL", out url) || !values.TryGetValue("SUPABASE_ANON_KEY", out key) || !IsClientKey(key))
            {
                Debug.LogWarning("Online play left out: no Supabase address with a publishable or anon key");
                AssetDatabase.DeleteAsset(target);
                return;
            }
            System.IO.Directory.CreateDirectory("Assets/Resources");
            System.IO.File.WriteAllText(target, "{\"url\":\"" + url + "\",\"key\":\"" + key + "\"}");
            AssetDatabase.ImportAsset(target);
        }

        static bool IsClientKey(string key)
        {
            if (key.StartsWith("sb_publishable_")) return true;
            string[] parts = key.Split('.');
            if (parts.Length != 3) return false;
            string body = parts[1].Replace('-', '+').Replace('_', '/');
            while (body.Length % 4 != 0) body += "=";
            return System.Text.Encoding.UTF8.GetString(Convert.FromBase64String(body)).Contains("\"role\":\"anon\"");
        }

        /// <summary>A release build whose Gradle project (with the compiled game) is then
        /// packaged as a library for Amoria.</summary>
        public static void Embedded()
        {
            Prepare();
            BuildReport report = BuildPipeline.BuildPlayer(new BuildPlayerOptions
            {
                scenes = PilotSceneBuilder.AllScenes,
                locationPathName = "Builds/embedded.apk",
                target = BuildTarget.Android,
                options = BuildOptions.None
            });
            if (report.summary.result != BuildResult.Succeeded)
                throw new Exception("Build failed: " + report.summary.result);
        }

        public static void ShotsThenApk()
        {
            Screenshots.Capture();
            Apk();
        }

        /// <summary>Scene and player settings; usable as a cloud build pre-export method.</summary>
        public static void Prepare()
        {
            OnlineConfig();
            PilotSceneBuilder.Create();
            PlayerSettings.Android.forceInternetPermission = true;
            PlayerSettings.productName = "Racing Universe";
            PlayerSettings.companyName = "DuoVerse";
            PlayerSettings.bundleVersion = "0.5.0";
            PlayerSettings.Android.bundleVersionCode = 5;
            PlayerSettings.SetApplicationIdentifier(NamedBuildTarget.Android, "com.duoverse.devtest");
            PlayerSettings.Android.minSdkVersion = AndroidSdkVersions.AndroidApiLevel26;
            PlayerSettings.SetScriptingBackend(NamedBuildTarget.Android, ScriptingImplementation.IL2CPP);
            // Developer builds are 64-bit only and favour build time: the PC has little memory.
            PlayerSettings.Android.targetArchitectures = AndroidArchitecture.ARM64;
            PlayerSettings.SetIl2CppCodeGeneration(NamedBuildTarget.Android, Il2CppCodeGeneration.OptimizeSize);
            PlayerSettings.defaultInterfaceOrientation = UIOrientation.LandscapeLeft;
            PlayerSettings.colorSpace = ColorSpace.Linear;
        }
    }
}
