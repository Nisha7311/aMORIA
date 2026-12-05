using System.Collections.Generic;
using DuoVerse.Core.Racing;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>The live 3D scene behind the menus: a mountain-road overlook above a neon
    /// city, the couple, and the selected vehicle on show.</summary>
    public class Showroom : MonoBehaviour
    {
        public Camera cam;
        public bool inspecting;

        Transform couple, wheelOfLights, balloon, copter, rotor;
        VehicleRig shown;
        float yaw = 28f, orbit = 262f, pitch = 11f, zoom = 1f;

        public void Assemble()
        {
            BuildOverlook();
            BuildCity();
            BuildMountains();
            BuildSky();
            couple = ProcMesh.Joint("Couple", transform, Vector3.zero);
            jackets[0] = Person(couple, new Vector3(-1.75f, 0, 0.4f), new Color(0.2f, 0.75f, 1f), false);
            jackets[1] = Person(couple, new Vector3(-1.08f, 0, 0.45f), new Color(1f, 0.25f, 0.75f), true);
            Names();
        }

        readonly TextMesh[] jackets = new TextMesh[2];

        /// <summary>Puts each player's current name on their jacket.</summary>
        public void Names()
        {
            if (jackets[0] == null) return;
            SaveData d = GameState.Career.Data;
            for (int i = 0; i < 2; i++)
            {
                string name = i == 0 ? d.king.name : d.queen.name;
                jackets[i].text = name + (i == 0 ? "\n\u2605" : "\n\u2665");
                jackets[i].characterSize = 0.0115f * Mathf.Min(1f, 6f / Mathf.Max(1, name.Length));
            }
        }

        public void Show(VehicleSpec spec, Owned owned)
        {
            if (shown != null) { if (Application.isPlaying) Destroy(shown.gameObject); else DestroyImmediate(shown.gameObject); }
            shown = VehicleFactory.Build(spec, owned, transform);
        }

        public void Turn(Vector2 drag) { orbit += drag.x * 260f; pitch = Mathf.Clamp(pitch - drag.y * 120f, 2f, 50f); }
        public void Zoom(float amount) { zoom = Mathf.Clamp(zoom + amount, 0.55f, 1.8f); }

        public void Frame(bool snap)
        {
            if (shown == null) return;
            BodyShape s = shown.spec.Body;
            couple.gameObject.SetActive(!inspecting);
            Vector3 place = inspecting ? new Vector3(0.6f, 0, 0.8f) : new Vector3(s.Bike ? 0.7f : 1.75f, 0, s.Bike ? -0.3f : 0.9f);
            shown.transform.localPosition = place;
            shown.transform.localRotation = Quaternion.Euler(0, inspecting ? 20f : s.Bike ? 62f : yaw, 0);
            Vector3 from, at;
            if (inspecting)
            {
                float size = (s.Length * 0.9f + 2.4f) * zoom;
                at = place + Vector3.up * (s.Ride + 0.45f);
                from = at + Quaternion.Euler(pitch, orbit, 0) * Vector3.back * size;
                // Look to the right of the vehicle so that it sits left of the stats panel.
                Vector3 right = Quaternion.LookRotation(at - from) * Vector3.right;
                at += right * size * 0.2f;
                from += right * size * 0.2f;
            }
            else
            {
                float sway = Application.isPlaying ? Mathf.Sin(Time.unscaledTime * 0.18f) : 0;
                from = new Vector3(sway * 0.35f, 2.15f + sway * 0.05f, -6.3f);
                at = new Vector3(0, 1.15f, 0.5f);
            }
            float k = snap ? 1f : 1 - Mathf.Exp(-6 * Time.unscaledDeltaTime);
            cam.transform.position = Vector3.Lerp(cam.transform.position, from, k);
            cam.transform.rotation = Quaternion.Slerp(cam.transform.rotation, Quaternion.LookRotation(at - from), k);
        }

        void LateUpdate()
        {
            Frame(false);
            float t = Time.unscaledTime;
            if (wheelOfLights != null) wheelOfLights.Rotate(0, 0, 5f * Time.unscaledDeltaTime, Space.Self);
            if (balloon != null) balloon.localPosition = new Vector3(-14 + Mathf.Sin(t * 0.07f) * 5, 20 + Mathf.Sin(t * 0.3f) * 0.8f, 95);
            if (copter != null)
            {
                copter.localPosition = new Vector3(Mathf.Sin(t * 0.12f) * 34, 21 + Mathf.Sin(t * 0.5f), 90 + Mathf.Cos(t * 0.12f) * 18);
                copter.localRotation = Quaternion.Euler(0, 90 + Mathf.Cos(t * 0.12f) * 90, 0);
                rotor.Rotate(0, 900 * Time.unscaledDeltaTime, 0);
            }
        }

        TextMesh Person(Transform parent, Vector3 at, Color colour, bool queen)
        {
            var go = new GameObject(queen ? "Second player" : "First player");
            go.SetActive(false);
            go.transform.SetParent(parent, false);
            go.transform.localPosition = at;
            go.transform.localRotation = Quaternion.Euler(0, queen ? -8 : 6, queen ? 5 : -2);
            go.transform.localScale = Vector3.one * (queen ? 0.95f : 1.03f);
            HumanoidBody b = go.AddComponent<HumanoidBody>();
            b.wrapped = false;
            b.skin = Kit.Solid(new Color(0.55f, 0.36f, 0.26f), 0.3f);
            b.hair = Kit.Solid(new Color(0.045f, 0.025f, 0.02f), 0.4f);
            b.shirt = Kit.Solid(queen ? new Color(0.1f, 0.035f, 0.1f) : new Color(0.03f, 0.04f, 0.075f), 0.42f, 0.2f);
            b.veshti = Kit.Solid(new Color(0.035f, 0.04f, 0.06f), 0.2f);
            b.border = Kit.Neon(colour, 1.6f);
            b.footwear = Kit.Solid(new Color(0.8f, 0.8f, 0.85f), 0.4f);
            go.SetActive(true);
            b.Assemble();
            Transform spine = go.transform.Find("Hips/Spine");
            TextMesh words = VehicleFactory.Label(spine, "", new Vector3(0, 0.24f, -0.135f), 0.0115f, colour, Quaternion.identity);
            words.lineSpacing = 0.85f;
            if (!queen) return words;
            Transform head = spine.Find("Head");
            ProcMesh.Part("Long hair", head, ProcMesh.Ellipsoid(new Vector3(0.13f, 0.22f, 0.085f), 18, 12), b.hair, new Vector3(0, -0.11f, -0.055f));
            ProcMesh.Part("Crown of hair", head, ProcMesh.Ellipsoid(new Vector3(0.11f, 0.1f, 0.115f), 18, 12), b.hair, new Vector3(0, 0.035f, -0.012f));
            return words;
        }

        void BuildOverlook()
        {
            Kit kit = Kit.Get;
            Transform t = ProcMesh.Joint("Overlook", transform, Vector3.zero);
            ProcMesh.Part("Deck", t, ProcMesh.Tube(11f, 11f, -0.4f, 0f, 1f, 64), kit.road, new Vector3(0, 0, -2.5f));
            ProcMesh.Part("Rim", t, ProcMesh.Tube(10.9f, 10.2f, -9f, -0.4f, 1f, 40), kit.stone, new Vector3(0, 0, -2.5f));
            var rail = new MeshBatch();
            var glowBlue = new MeshBatch();
            var glowPink = new MeshBatch();
            for (int i = -22; i <= 22; i++)
            {
                float a = i * 4.2f * Mathf.Deg2Rad, b = (i + 1) * 4.2f * Mathf.Deg2Rad;
                Vector3 p = new Vector3(Mathf.Sin(a) * 9.8f, 0, -2.5f + Mathf.Cos(a) * 9.8f), q = new Vector3(Mathf.Sin(b) * 9.8f, 0, -2.5f + Mathf.Cos(b) * 9.8f);
                Vector3 d = q - p, mid = (p + q) / 2;
                float turn = Mathf.Atan2(-d.z, d.x) * Mathf.Rad2Deg;
                rail.Box(p + Vector3.up * 0.4f, new Vector3(0.05f, 0.4f, 0.05f), turn);
                rail.Box(mid + Vector3.up * 0.78f, new Vector3(d.magnitude / 2, 0.06f, 0.05f), turn);
                rail.Box(mid + Vector3.up * 0.48f, new Vector3(d.magnitude / 2, 0.035f, 0.03f), turn);
                (i < 0 ? glowBlue : glowPink).Box(mid * 0.985f + new Vector3(0, 0.015f, -0.037f), new Vector3(d.magnitude / 2, 0.012f, 0.04f), turn);
            }
            rail.Build("Rail", t, Kit.Solid(new Color(0.42f, 0.45f, 0.55f), 0.6f, 0.8f), false);
            glowBlue.Build("Blue strip", t, Kit.Neon(new Color(0.15f, 0.7f, 1f), 3f), false);
            glowPink.Build("Pink strip", t, Kit.Neon(new Color(1f, 0.15f, 0.7f), 3f), false);
            Lamp(t, new Vector3(-5, 3.4f, -1), new Color(0.2f, 0.6f, 1f), 11);
            Lamp(t, new Vector3(5.5f, 2.6f, 2.5f), new Color(1f, 0.2f, 0.7f), 11);
            Lamp(t, new Vector3(1, 4, -5), new Color(1f, 0.85f, 0.8f), 12);
            Light fill = ProcMesh.Joint("Fill", t, Vector3.zero).gameObject.AddComponent<Light>();
            fill.type = LightType.Directional; fill.color = new Color(0.75f, 0.7f, 1f); fill.intensity = 0.85f;
            fill.transform.localRotation = Quaternion.Euler(28f, 20f, 0);
        }

        static void Lamp(Transform parent, Vector3 at, Color colour, float range)
        {
            Light l = ProcMesh.Joint("Lamp", parent, at).gameObject.AddComponent<Light>();
            l.type = LightType.Point; l.color = colour; l.range = range; l.intensity = 14f;
        }

        void BuildCity()
        {
            Transform t = ProcMesh.Joint("City", transform, new Vector3(0, -22f, 0));
            var random = new System.Random(77);
            var shells = new ChunkSet(500f);
            Material[] walls = { Kit.Solid(new Color(0.07f, 0.09f, 0.18f), 0.7f, 0.5f), Kit.Solid(new Color(0.12f, 0.09f, 0.2f), 0.6f, 0.4f), Kit.Solid(new Color(0.05f, 0.12f, 0.2f), 0.7f, 0.6f) };
            Material[] lights = { Kit.Neon(new Color(0.2f, 0.75f, 1f), 1.8f), Kit.Neon(new Color(1f, 0.25f, 0.75f), 1.8f), Kit.Neon(new Color(1f, 0.75f, 0.4f), 1.5f) };
            for (int i = 0; i < 150; i++)
            {
                float x = -95 + (float)random.NextDouble() * 105, z = 38 + (float)random.NextDouble() * 120;
                float h = 6 + Mathf.Pow((float)random.NextDouble(), 2.2f) * 33, w = 1.4f + (float)random.NextDouble() * 2.2f;
                float turn = random.Next(40) - 20;
                shells.At(x, z, walls[i % 3]).Box(new Vector3(x, h / 2, z), new Vector3(w, h / 2, w), turn);
                Material glow = lights[random.Next(3)];
                for (float y = 1.5f; y < h - 0.5f; y += 1.3f)
                    if (random.Next(3) > 0) shells.At(x, z, glow).Box(new Vector3(x, y, z), new Vector3(w * (0.4f + 0.6f * (float)random.NextDouble()), 0.07f, w + 0.03f), turn);
                if (h > 24) shells.At(x, z, glow).Box(new Vector3(x, h + 1.8f, z), new Vector3(0.1f, 1.8f, 0.1f), turn);
            }
            for (int i = 0; i < 700; i++)
            {
                float x = -100 + (float)random.NextDouble() * 150, z = 30 + (float)random.NextDouble() * 140;
                shells.At(x, z, lights[random.Next(3)]).Box(new Vector3(x, 0.2f, z), Vector3.one * 0.16f, 0);
            }
            shells.Build(t);
            var land = new MeshBatch();
            land.Box(new Vector3(0, -1.2f, 120), new Vector3(300, 1, 150), 0);
            land.Build("Land", t, Kit.Solid(new Color(0.045f, 0.055f, 0.1f), 0.2f), false);
            var sea = new MeshBatch();
            sea.Box(new Vector3(48, -0.14f, 115), new Vector3(34, 0.05f, 105), -8);
            sea.Build("Bay", t, Kit.Solid(new Color(0.09f, 0.1f, 0.2f), 0.93f, 0.75f), false);
            var bridge = new MeshBatch();
            bridge.Box(new Vector3(40, 3, 112), new Vector3(40, 0.3f, 1), 6);
            for (int i = -1; i <= 1; i += 2) bridge.Box(new Vector3(40 + i * 16, 8, 112 - i * 1.7f), new Vector3(0.5f, 8, 0.5f), 6);
            bridge.Build("Bridge", t, Kit.Neon(new Color(1f, 0.55f, 0.3f), 1.1f), false);

            wheelOfLights = ProcMesh.Joint("Observation wheel", t, new Vector3(2, 14, 72));
            Material rim = Kit.Neon(new Color(0.85f, 0.25f, 1f), 3f);
            ProcMesh.Part("Rim", wheelOfLights, ProcMesh.Wheel(8f, 0.14f, 48, 6), rim, Vector3.zero, Quaternion.Euler(0, 90, 0));
            for (int i = 0; i < 12; i++)
            {
                Vector3 end = Quaternion.Euler(0, 0, i * 30) * Vector3.up * 8f;
                ProcMesh.Rod("Spoke", wheelOfLights, Vector3.zero, end, 0.06f, rim);
                ProcMesh.Part("Pod", wheelOfLights, ProcMesh.Ellipsoid(Vector3.one * 0.55f, 8, 6), lights[i % 3], end);
            }
            ProcMesh.Rod("Leg", t, new Vector3(-1.5f, 0, 72), new Vector3(2, 14, 72), 0.25f, walls[0]);
            ProcMesh.Rod("Leg", t, new Vector3(5.5f, 0, 72), new Vector3(2, 14, 72), 0.25f, walls[0]);
        }

        void BuildMountains()
        {
            var rock = new MeshBatch();
            var snow = new MeshBatch();
            var woods = new MeshBatch();
            var random = new System.Random(5);
            System.Action<Vector3, float, float> peak = (at, radius, height) =>
            {
                float turn = random.Next(60);
                rock.Lathe(at, 7, turn, new Vector2(radius, 0), new Vector2(radius * 0.58f, height * 0.45f), new Vector2(radius * 0.27f, height * 0.76f));
                snow.Lathe(at, 7, turn, new Vector2(radius * 0.27f, height * 0.76f), new Vector2(radius * 0.14f, height * 0.9f), new Vector2(0.05f, height));
            };
            peak(new Vector3(64, -22, 105), 34, 58);
            peak(new Vector3(98, -22, 140), 44, 70);
            peak(new Vector3(36, -22, 175), 36, 46);
            for (int i = 0; i < 14; i++) peak(new Vector3(-190 + i * 30, -24, 215 + random.Next(30)), 24 + random.Next(16), 26 + random.Next(16));
            for (int i = 0; i < 260; i++)
            {
                float x = 12 + (float)random.NextDouble() * 34, z = 12 + (float)random.NextDouble() * 42;
                woods.Lathe(new Vector3(x, -14 + (x - 12) * 0.42f + (float)random.NextDouble() * 2, z), 6, random.Next(60), new Vector2(0.9f, 0), new Vector2(0.03f, 2.6f));
            }
            rock.Build("Mountains", transform, Kit.Solid(new Color(0.12f, 0.11f, 0.2f), 0.12f), false);
            snow.Build("Snow", transform, Kit.Solid(new Color(0.75f, 0.72f, 0.88f), 0.35f), false);
            woods.Build("Pines", transform, Kit.Solid(new Color(0.04f, 0.1f, 0.11f), 0.1f), false);
            var cliff = new MeshBatch();
            cliff.Box(new Vector3(34, -18, 38), new Vector3(13, 15, 16), 22);
            cliff.Box(new Vector3(43, -10, 55), new Vector3(10, 17, 13), -14);
            cliff.Build("Cliff", transform, Kit.Get.stone, false);
            var fall = new MeshBatch();
            for (int i = 0; i < 5; i++) fall.Box(new Vector3(24.5f + i * 0.55f, -11 - i % 2, 29.4f + i * 0.2f), new Vector3(0.2f, 8.2f, 0.12f), 22);
            fall.Build("Waterfall", transform, Kit.Neon(new Color(0.55f, 0.7f, 1f), 0.9f), false);
        }

        void BuildSky()
        {
            balloon = ProcMesh.Joint("Balloon", transform, new Vector3(-14, 20, 95));
            ProcMesh.Part("Envelope", balloon, ProcMesh.Ellipsoid(new Vector3(2.8f, 3.3f, 2.8f), 20, 14), Kit.Solid(new Color(0.85f, 0.45f, 0.12f), 0.35f), Vector3.zero);
            ProcMesh.Part("Band", balloon, ProcMesh.Tube(2.84f, 2.84f, -0.4f, 0.4f, 1f, 24), Kit.Solid(new Color(0.1f, 0.16f, 0.45f), 0.35f), Vector3.zero);
            ProcMesh.Part("Basket", balloon, ProcMesh.Box(new Vector3(0.9f, 0.7f, 0.9f)), Kit.Solid(new Color(0.25f, 0.14f, 0.07f), 0.1f), new Vector3(0, -4.4f, 0));
            copter = ProcMesh.Joint("Helicopter", transform, new Vector3(10, 21, 90));
            Material hull = Kit.Solid(new Color(0.08f, 0.09f, 0.13f), 0.7f, 0.6f);
            ProcMesh.Part("Cabin", copter, ProcMesh.Ellipsoid(new Vector3(0.8f, 0.75f, 1.7f), 16, 10), hull, Vector3.zero);
            ProcMesh.Rod("Boom", copter, new Vector3(0, 0.1f, -1.4f), new Vector3(0, 0.45f, -4f), 0.15f, hull);
            rotor = ProcMesh.Joint("Rotor", copter, new Vector3(0, 1f, 0));
            ProcMesh.Part("Blade", rotor, ProcMesh.Box(new Vector3(6.4f, 0.04f, 0.2f)), hull, Vector3.zero);
            ProcMesh.Part("Blade", rotor, ProcMesh.Box(new Vector3(0.2f, 0.04f, 6.4f)), hull, Vector3.zero);
            ProcMesh.Part("Beacon", copter, ProcMesh.Ellipsoid(Vector3.one * 0.16f, 8, 6), Kit.Neon(new Color(1f, 0.8f, 0.4f), 8f), new Vector3(0, -0.75f, 0.8f));
        }
    }

    /// <summary>Renders a small picture of any vehicle for the garage cards.</summary>
    public static class Thumbnails
    {
        static readonly Dictionary<string, RenderTexture> cache = new Dictionary<string, RenderTexture>();

        public static RenderTexture For(VehicleSpec spec, Owned owned)
        {
            uint paint = owned != null ? owned.paint : spec.Body.Paint;
            string key = spec.Id + paint + (owned != null ? "/" + owned.rims + owned.spoiler + owned.kit : "");
            RenderTexture picture;
            if (cache.TryGetValue(key, out picture) && picture != null && picture.IsCreated()) return picture;
            picture = new RenderTexture(320, 180, 24, RenderTextureFormat.ARGB32);
            picture.Create();
            Vector3 booth = new Vector3(0, -400f, 0);
            VehicleRig rig = VehicleFactory.Build(spec, owned, null);
            rig.transform.position = booth;
            rig.transform.rotation = Quaternion.Euler(0, 0, 0);
            var eye = new GameObject("Thumbnail camera").AddComponent<Camera>();
            eye.clearFlags = CameraClearFlags.SolidColor;
            eye.backgroundColor = new Color(0.07f, 0.09f, 0.2f, 1);
            eye.fieldOfView = 30f; eye.farClipPlane = 40f;
            float size = spec.Body.Length * 1.25f + spec.Body.WheelRadius * 1.4f + 0.8f;
            Vector3 focus = booth + Vector3.up * (spec.Body.Ride + 0.4f);
            eye.transform.position = focus + Quaternion.Euler(13f, spec.Body.Bike ? -75f : -48f, 0) * Vector3.forward * -size;
            eye.transform.position = focus + Quaternion.Euler(13f, spec.Body.Bike ? -100f : -132f, 0) * Vector3.back * size;
            eye.transform.LookAt(focus);
            var key1 = new GameObject("Thumbnail light").AddComponent<Light>();
            key1.type = LightType.Point; key1.range = 20f; key1.intensity = 40f;
            key1.transform.position = eye.transform.position + Vector3.up * 2f;
            eye.targetTexture = picture;
            eye.Render();
            eye.targetTexture = null;
            Object.DestroyImmediate(rig.gameObject);
            Object.DestroyImmediate(eye.gameObject);
            Object.DestroyImmediate(key1.gameObject);
            cache[key] = picture;
            return picture;
        }
    }
}
