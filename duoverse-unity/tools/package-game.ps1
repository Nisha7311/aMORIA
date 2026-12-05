# Packages the compiled game as an Android library for Amoria.
# Run after the Unity build "DuoVerse.EditorTools.BuildAndroid.Embedded", which leaves a
# complete Gradle project behind. Output: app\libs\unityLibrary-release.aar
param(
    [string]$Editor = "C:\Program Files\Unity\Hub\Editor\6000.3.30f1\Editor"
)
$ErrorActionPreference = 'Stop'
$repo = Resolve-Path "$PSScriptRoot\..\.."
$gradleProject = "$repo\duoverse-unity\Library\Bee\Android\Prj\IL2CPP\Gradle"
$player = "$Editor\Data\PlaybackEngines\AndroidPlayer"
if (-not (Test-Path "$gradleProject\unityLibrary\build.gradle")) { throw "Build the game first: no Gradle project at $gradleProject" }

$launcher = (Get-ChildItem "$player\Tools\gradle\lib\gradle-launcher-*.jar" | Select-Object -First 1).FullName
$env:JAVA_HOME = "$player\OpenJDK"
$env:ANDROID_HOME = "$player\SDK"
Push-Location $gradleProject
try {
    & "$env:JAVA_HOME\bin\java.exe" "-Xmx256m" -classpath $launcher org.gradle.launcher.GradleMain ":unityLibrary:assembleRelease" "--console=plain" "--max-workers=2" "-Dorg.gradle.jvmargs=-Xmx1600m"
    if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit code $LASTEXITCODE" }
    & "$env:JAVA_HOME\bin\java.exe" -classpath $launcher org.gradle.launcher.GradleMain "--stop" | Out-Null
}
finally { Pop-Location }

$aar = "$gradleProject\unityLibrary\build\outputs\aar\unityLibrary-release.aar"
New-Item -ItemType Directory -Force "$repo\app\libs" | Out-Null
Copy-Item $aar "$repo\app\libs\unityLibrary-release.aar" -Force
Get-Item "$repo\app\libs\unityLibrary-release.aar" | Select-Object Name, Length
