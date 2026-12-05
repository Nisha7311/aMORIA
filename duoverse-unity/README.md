# DuoVerse Unity project (pilot: Thanjavur)

**Status: never opened in Unity, never compiled by Unity, never built. There is no
playable build and no APK.** Only the pure classes in `Assets/DuoVerse/Core` and the
tools below have been run.

## Convert map data and run tests without Unity

Uses the C# compiler built into Windows. Run from this folder, as typed commands (no
script file, no execution-policy change, nothing installed):

```powershell
Add-Type -Path (Get-ChildItem Assets\DuoVerse\Core, tools -Recurse -Filter *.cs).FullName -ReferencedAssemblies System, System.Web.Extensions, System.Core
```

```powershell
[GeoConvert]::Run($PWD.Path)
```

```powershell
[GeoTests]::Run($PWD.Path)
```

Use a new PowerShell window after changing any `.cs` file.

## Open and build (on a permitted Unity machine)

See `../docs/duoverse/UNITY_ARCHITECTURE.md`.

## Map data

`GeoData/` and `Assets/Resources/Geo/` contain OpenStreetMap data,
(c) OpenStreetMap contributors, Open Database License 1.0. Keep this attribution in the
game and in any copy of the data.
