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
                scenes = new[] { PilotSceneBuilder.ScenePath },
                locationPathName = "Builds/DuoVerse-devtest-0.2.0.apk",
                target = BuildTarget.Android,
                options = BuildOptions.Development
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
            PilotSceneBuilder.Create();
            PlayerSettings.productName = "DuoVerse DevTest";
            PlayerSettings.companyName = "DuoVerse";
            PlayerSettings.bundleVersion = "0.2.0";
            PlayerSettings.Android.bundleVersionCode = 2;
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
