using System.Collections.Generic;
using DuoVerse.Core.Racing;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>The visible parts of a built vehicle that move or light up.</summary>
    public class VehicleRig : MonoBehaviour
    {
        public readonly List<Transform> wheels = new List<Transform>();
        public readonly List<Transform> steering = new List<Transform>();
        public readonly List<GameObject> brakeLights = new List<GameObject>();
        public readonly List<GameObject> flames = new List<GameObject>();
        public Transform body;
        public VehicleSpec spec;
        public float wheelRadius, frontZ, rearZ, track;
        public Vector3 seat;

        public void Animate(float forwardSpeed, float steer, bool braking, bool nitro)
        {
            float roll = forwardSpeed / wheelRadius * Mathf.Rad2Deg * Time.deltaTime;
            foreach (Transform w in wheels) w.Rotate(roll, 0, 0, Space.Self);
            Quaternion turn = Quaternion.Euler(0, steer * Mathf.Lerp(30f, 9f, Mathf.Abs(forwardSpeed) / 40f), 0);
            foreach (Transform s in steering) s.localRotation = Quaternion.Slerp(s.localRotation, turn, 1 - Mathf.Exp(-10 * Time.deltaTime));
            foreach (GameObject b in brakeLights) if (b.activeSelf != braking) b.SetActive(braking);
            foreach (GameObject f in flames)
            {
                if (f.activeSelf != nitro) f.SetActive(nitro);
                if (nitro) f.transform.localScale = new Vector3(1, 1, Random.Range(0.7f, 1.4f));
            }
        }
    }

    /// <summary>Builds each catalog vehicle's body in code from its own proportions,
    /// colour and the owner's customisation. Original geometry; no brands.</summary>
    public static class VehicleFactory
    {
        public static VehicleRig Build(VehicleSpec spec, Owned owned, Transform parent)
        {
            GameObject root = new GameObject(spec.Name);
            if (parent != null) root.transform.SetParent(parent, false);
            VehicleRig rig = root.AddComponent<VehicleRig>();
            rig.spec = spec;
            rig.body = ProcMesh.Joint("Body", root.transform, Vector3.zero);
            if (owned == null) owned = new Owned { id = spec.Id, paint = spec.Body.Paint };
            if (spec.Body.Bike) Bike(rig, spec, owned); else Car(rig, spec, owned);
            if (owned.neon != 0) UnderGlow(rig, spec, Kit.Rgb(owned.neon));
            return rig;
        }

        static Material Paint(uint colour) { return Kit.Solid(Kit.Rgb(colour), 0.86f, 0.55f); }
        static Material Rubber { get { return Kit.Solid(new Color(0.03f, 0.03f, 0.035f), 0.2f); } }
        static Material Chrome { get { return Kit.Solid(new Color(0.75f, 0.77f, 0.8f), 0.82f, 0.95f); } }
        static Material Dark { get { return Kit.Solid(new Color(0.06f, 0.065f, 0.075f), 0.45f, 0.3f); } }
        static Material Glass { get { return Kit.Solid(new Color(0.04f, 0.07f, 0.1f), 0.95f, 0.65f); } }

        static Transform Wheel(VehicleRig rig, Transform parent, Vector3 at, float radius, float width, int rims, float side)
        {
            Transform w = ProcMesh.Joint("Wheel", parent, at);
            float tube = radius * 0.24f;
            Transform tyre = ProcMesh.Part("Tyre", w, ProcMesh.Wheel(radius - tube, tube, 28, 10), Rubber, Vector3.zero);
            tyre.localScale = new Vector3(width / (2 * tube), 1, 1);
            Material rim = rims == 3 ? Kit.Solid(new Color(0.95f, 0.72f, 0.25f), 0.75f, 0.95f) : rims == 4 ? Dark : Chrome;
            ProcMesh.Part("Disc", w, ProcMesh.Wheel(radius - 2.1f * tube, 0.018f, 28, 8), rim, new Vector3(side * width * 0.36f, 0, 0));
            ProcMesh.Rod("Hub", w, new Vector3(-width * 0.42f, 0, 0), new Vector3(width * 0.44f, 0, 0), radius * 0.13f, rim);
            int spokes = rims == 1 ? 6 : rims == 2 ? 10 : rims >= 3 ? 8 : 5;
            for (int i = 0; i < spokes; i++)
                ProcMesh.Rod("Spoke", w, new Vector3(side * width * 0.34f, 0, 0),
                    new Vector3(side * width * 0.34f, 0, 0) + Quaternion.Euler(i * 360f / spokes, 0, 0) * Vector3.up * (radius - 2.1f * tube),
                    radius * (rims == 2 ? 0.026f : 0.045f), rim);
            rig.wheels.Add(w);
            return w;
        }

        struct Section { public float z, bottom, top, low, high; }

        static Section Sec(float z, float bottom, float top, float low, float high) { return new Section { z = z, bottom = bottom, top = top, low = low, high = high }; }

        /// <summary>Skin stretched over cross sections ordered from rear to front.</summary>
        static void Loft(string name, Transform parent, Material material, params Section[] s)
        {
            var verts = new List<Vector3>();
            var tris = new List<int>();
            System.Func<Section, int, Vector3> p = (q, k) =>
            {
                float side = q.top - q.bottom, belt = q.bottom + side * 0.62f, sill = q.bottom + side * 0.18f;
                switch (k)
                {
                    case 0: return new Vector3(-q.low * 0.86f, q.bottom, q.z);
                    case 1: return new Vector3(-q.low, sill, q.z);
                    case 2: return new Vector3(-q.low, belt, q.z);
                    case 3: return new Vector3(-q.high, q.top - side * 0.04f, q.z);
                    case 4: return new Vector3(-q.high * 0.6f, q.top, q.z);
                    case 5: return new Vector3(q.high * 0.6f, q.top, q.z);
                    case 6: return new Vector3(q.high, q.top - side * 0.04f, q.z);
                    case 7: return new Vector3(q.low, belt, q.z);
                    case 8: return new Vector3(q.low, sill, q.z);
                    default: return new Vector3(q.low * 0.86f, q.bottom, q.z);
                }
            };
            for (int k = 0; k < 10; k++)
            {
                int start = verts.Count;
                foreach (Section q in s) { verts.Add(p(q, k)); verts.Add(p(q, (k + 1) % 10)); }
                for (int i = 0; i + 1 < s.Length; i++)
                {
                    int a = start + i * 2, b = a + 1, c = a + 2, d = a + 3;
                    tris.Add(a); tris.Add(c); tris.Add(b);
                    tris.Add(b); tris.Add(c); tris.Add(d);
                }
            }
            for (int end = 0; end < 2; end++)
            {
                Section q = s[end == 0 ? 0 : s.Length - 1];
                int start = verts.Count;
                for (int k = 0; k < 10; k++) verts.Add(p(q, k));
                for (int k = 1; k < 9; k++)
                {
                    tris.Add(start);
                    if (end == 0) { tris.Add(start + k); tris.Add(start + k + 1); }
                    else { tris.Add(start + k + 1); tris.Add(start + k); }
                }
            }
            // Orient every triangle away from the loft's axis, whatever the winding above.
            Vector3 mid = Vector3.zero;
            foreach (Section q in s) mid += new Vector3(0, (q.top + q.bottom) / 2, q.z);
            mid /= s.Length;
            for (int i = 0; i < tris.Count; i += 3)
            {
                Vector3 a = verts[tris[i]], b = verts[tris[i + 1]], c = verts[tris[i + 2]];
                Vector3 centre = (a + b + c) / 3, axis = new Vector3(0, mid.y, Mathf.Lerp(centre.z, mid.z, 0.15f));
                if (Vector3.Dot(Vector3.Cross(b - a, c - a), centre - axis) < 0) { int t = tris[i + 1]; tris[i + 1] = tris[i + 2]; tris[i + 2] = t; }
            }
            var mesh = new Mesh { name = name };
            mesh.SetVertices(verts);
            mesh.SetTriangles(tris, 0);
            mesh.RecalculateNormals();
            mesh.RecalculateBounds();
            ProcMesh.Part(name, parent, mesh, material, Vector3.zero);
        }

        static Transform Block(string name, Transform parent, Material m, Vector3 at, Vector3 size, float pitch = 0)
        {
            return ProcMesh.Part(name, parent, ProcMesh.Box(size), m, at, Quaternion.Euler(pitch, 0, 0));
        }

        static void Car(VehicleRig rig, VehicleSpec spec, Owned owned)
        {
            BodyShape s = spec.Body;
            Transform body = rig.body;
            Material paint = Paint(owned.paint);
            float half = s.Width / 2, length = s.Length, front = length / 2, back = -length / 2;
            float ride = s.Ride, h = s.Height, wr = s.WheelRadius;
            float tyre = Mathf.Clamp(wr * 0.72f, 0.2f, 0.62f);
            rig.wheelRadius = wr;
            rig.frontZ = front - wr * 1.65f;
            rig.rearZ = back + wr * 1.55f;
            rig.track = s.OpenWheels ? half : half - tyre * 0.38f;

            if (s.OpenWheels)
            {
                Loft("Tub", body, paint, Sec(back + 0.3f, ride + 0.05f, ride + h * 1.5f, 0.28f, 0.2f), Sec(-0.6f, ride, ride + h * 1.8f, 0.42f, 0.24f),
                    Sec(0.5f, ride, ride + h * 1.1f, 0.32f, 0.2f), Sec(front - 0.9f, ride + 0.05f, ride + h * 0.8f, 0.17f, 0.12f), Sec(front, ride + 0.07f, ride + h * 0.45f, 0.07f, 0.05f));
                Loft("Pods", body, paint, Sec(back + 0.9f, ride, ride + h * 0.7f, 0.56f, 0.45f), Sec(0.1f, ride, ride + h * 0.95f, 0.72f, 0.6f), Sec(0.55f, ride, ride + h * 0.6f, 0.62f, 0.5f));
                Block("Front wing", body, Dark, new Vector3(0, ride + 0.06f, front - 0.12f), new Vector3(s.Width, 0.04f, 0.42f), -4);
                Block("Rear wing", body, paint, new Vector3(0, ride + 0.85f, back + 0.18f), new Vector3(s.Width * 0.62f, 0.05f, 0.42f), -9);
                for (int x = -1; x <= 1; x += 2)
                {
                    Block("Endplate", body, Dark, new Vector3(x * s.Width * 0.31f, ride + 0.76f, back + 0.18f), new Vector3(0.04f, 0.32f, 0.46f));
                    Block("Endplate front", body, paint, new Vector3(x * s.Width * 0.5f, ride + 0.12f, front - 0.12f), new Vector3(0.04f, 0.16f, 0.46f));
                    ProcMesh.Rod("Wing post", body, new Vector3(x * 0.16f, ride + 0.3f, back + 0.4f), new Vector3(x * 0.16f, ride + 0.85f, back + 0.18f), 0.025f, Dark);
                }
                ProcMesh.Part("Helmet", body, ProcMesh.Ellipsoid(new Vector3(0.15f, 0.15f, 0.16f)), Paint(0xF2B705u), new Vector3(0, ride + h * 1.8f + 0.05f, -0.15f));
                ProcMesh.Rod("Halo", body, new Vector3(0, ride + h * 1.3f, 0.35f), new Vector3(0, ride + h * 2.35f, 0.02f), 0.03f, Dark);
            }
            else
            {
                float noseTop = ride + h * (0.82f - s.Taper * 0.75f), noseHalf = half * (0.9f - s.Taper * 0.4f);
                Loft("Shell", body, paint,
                    Sec(back, ride + 0.12f, ride + h * 0.86f, half * 0.86f, half * 0.72f),
                    Sec(back + 0.22f, ride + 0.03f, ride + h * 1.02f, half * 0.97f, half * 0.82f),
                    Sec(rig.rearZ, ride, ride + h * 1.08f, half, half * 0.86f),
                    Sec(rig.rearZ + length * 0.17f, ride, ride + h, half * 0.93f, half * 0.8f),
                    Sec(rig.frontZ - length * 0.17f, ride, ride + h * 0.93f, half * 0.92f, half * 0.8f),
                    Sec(rig.frontZ, ride, ride + h * (0.95f - s.Taper * 0.35f), half * 0.99f, half * 0.82f),
                    Sec(front - 0.2f, ride + 0.03f, noseTop + 0.04f, noseHalf * 1.05f, noseHalf * 0.82f),
                    Sec(front, ride + 0.1f, noseTop - 0.07f, noseHalf * 0.9f, noseHalf * 0.66f));

                float cabinFront = front - s.CabinStart, cabinBack = cabinFront - s.CabinLength;
                float deck = ride + h * 0.9f, roof = ride + h + s.CabinHeight;
                if (s.OpenTop)
                {
                    Block("Windscreen", body, Glass, new Vector3(0, deck + s.CabinHeight * 0.45f, cabinFront - 0.1f), new Vector3(s.Width * 0.76f, s.CabinHeight * 0.8f, 0.04f), -18);
                    for (int x = -1; x <= 1; x += 2)
                    {
                        ProcMesh.Rod("Roll bar", body, new Vector3(x * half * 0.7f, deck, cabinBack + 0.2f), new Vector3(x * half * 0.7f, roof, cabinBack + 0.35f), 0.045f, Dark);
                        Block("Seat", body, Dark, new Vector3(x * half * 0.4f, deck + 0.22f, cabinBack + 0.65f), new Vector3(0.42f, 0.5f, 0.12f), -12);
                    }
                    ProcMesh.Rod("Roll top", body, new Vector3(-half * 0.7f, roof, cabinBack + 0.35f), new Vector3(half * 0.7f, roof, cabinBack + 0.35f), 0.045f, Dark);
                }
                else
                {
                    float roofFront = cabinFront - s.CabinLength * 0.38f, roofBack = cabinBack + s.CabinLength * 0.2f;
                    Loft("Glasshouse", body, Glass,
                        Sec(cabinBack - 0.28f, deck, deck + 0.14f, half * 0.76f, half * 0.7f),
                        Sec(roofBack, deck, roof, half * 0.8f, half * 0.6f),
                        Sec(roofFront, deck, roof, half * 0.81f, half * 0.61f),
                        Sec(cabinFront + 0.18f, deck, deck + 0.08f, half * 0.78f, half * 0.72f));
                    Loft("Roof", body, paint,
                        Sec(roofBack - 0.04f, roof - 0.045f, roof + 0.035f, half * 0.62f, half * 0.54f),
                        Sec(roofFront + 0.04f, roof - 0.045f, roof + 0.035f, half * 0.63f, half * 0.55f));
                    for (int x = -1; x <= 1; x += 2)
                    {
                        ProcMesh.Rod("Pillar", body, new Vector3(x * half * 0.79f, deck + 0.05f, (roofBack + roofFront) / 2 - 0.05f), new Vector3(x * half * 0.62f, roof - 0.02f, (roofBack + roofFront) / 2 - 0.1f), 0.035f, paint);
                        ProcMesh.Rod("A pillar", body, new Vector3(x * half * 0.75f, deck + 0.05f, cabinFront + 0.16f), new Vector3(x * half * 0.6f, roof, roofFront), 0.032f, paint);
                    }
                }

                Material head = Kit.Neon(new Color(0.8f, 0.92f, 1f), 2.2f), tail = Kit.Neon(new Color(1f, 0.05f, 0.12f), 1.4f);
                for (int x = -1; x <= 1; x += 2)
                {
                    Block("Headlight", body, head, new Vector3(x * noseHalf * 0.55f, noseTop - 0.05f, front - 0.015f), new Vector3(noseHalf * 0.46f, 0.055f, 0.06f));
                    Block("Mirror", body, paint, new Vector3(x * (half + 0.09f), deck + 0.14f, cabinFront - 0.02f), new Vector3(0.2f, 0.09f, 0.12f));
                    Block("Intake", body, Dark, new Vector3(x * half * 0.985f, ride + h * 0.45f, rig.rearZ + wr * 1.55f), new Vector3(0.05f, h * 0.38f, 0.45f));
                    ProcMesh.Part("Exhaust", body, ProcMesh.Wheel(0.07f, 0.022f, 14, 6), Chrome, new Vector3(x * half * 0.42f, ride + 0.2f, back + 0.01f), Quaternion.Euler(0, 90, 0));
                }
                Block("Tail strip", body, tail, new Vector3(0, ride + h * 0.7f, back - 0.005f), new Vector3(s.Width * 0.74f, 0.045f, 0.03f));
                rig.brakeLights.Add(Block("Brake", body, Kit.Neon(new Color(1f, 0.05f, 0.05f), 6f), new Vector3(0, ride + h * 0.7f, back - 0.02f), new Vector3(s.Width * 0.76f, 0.09f, 0.03f)).gameObject);
                Block("Grille", body, Dark, new Vector3(0, ride + 0.18f, front - 0.005f), new Vector3(noseHalf * 1.1f, 0.15f, 0.05f));
                Block("Floor", body, Dark, new Vector3(0, ride + 0.02f, 0), new Vector3(s.Width * 0.9f, 0.07f, length * 0.9f));
                Block("Plate", body, Kit.Solid(new Color(0.86f, 0.87f, 0.9f), 0.5f), new Vector3(0, ride + h * 0.42f, back - 0.012f), new Vector3(0.46f, 0.13f, 0.01f));
                if (spec.Id == VehicleCatalog.KingRide || spec.Id == VehicleCatalog.QueenRide)
                    Label(body, GameState.Career.Data.king.name + " ♥ " + GameState.Career.Data.queen.name, new Vector3(0, ride + h * 0.42f, back - 0.03f), 0.016f, new Color(0.7f, 0.05f, 0.4f), Quaternion.identity);

                if (owned.kit >= 1)
                {
                    Block("Splitter", body, Dark, new Vector3(0, ride + 0.05f, front + 0.05f), new Vector3(noseHalf * 2.15f, 0.04f, 0.3f));
                    for (int x = -1; x <= 1; x += 2) Block("Skirt", body, Dark, new Vector3(x * (half + 0.015f), ride + 0.07f, 0), new Vector3(0.1f, 0.1f, length - wr * 6.2f));
                }
                if (owned.kit >= 2)
                    for (int i = -2; i <= 2; i++) Block("Diffuser", body, Dark, new Vector3(i * half * 0.28f, ride + 0.1f, back + 0.08f), new Vector3(0.035f, 0.18f, 0.35f), 12);

                float wing = Mathf.Max(s.Wing, owned.spoiler == 1 ? 0.07f : owned.spoiler == 2 ? 0.28f : owned.spoiler == 3 ? 0.5f : 0);
                if (wing > 0.03f)
                {
                    float y = ride + h * 1.02f + wing * 0.55f;
                    Block("Spoiler", body, owned.spoiler == 3 ? Dark : paint, new Vector3(0, y, back + 0.22f), new Vector3(s.Width * (0.7f + wing * 0.35f), 0.045f, 0.2f + wing * 0.3f), -7);
                    if (wing > 0.15f)
                        for (int x = -1; x <= 1; x += 2) ProcMesh.Rod("Stay", body, new Vector3(x * half * 0.5f, ride + h * 0.95f, back + 0.3f), new Vector3(x * half * 0.5f, y, back + 0.22f), 0.028f, Dark);
                }
            }

            for (int end = 0; end < 2; end++)
                for (int x = -1; x <= 1; x += 2)
                {
                    float z = end == 0 ? rig.frontZ : rig.rearZ;
                    Transform parent = rig.transform;
                    if (end == 0)
                    {
                        parent = ProcMesh.Joint("Steer", rig.transform, new Vector3(x * rig.track, wr, z));
                        rig.steering.Add(parent);
                    }
                    Wheel(rig, parent, end == 0 ? Vector3.zero : new Vector3(x * rig.track, wr, z), wr, tyre, owned.rims, x);
                    if (!s.OpenWheels)
                        ProcMesh.Part("Arch", body, ProcMesh.Wheel(wr + 0.045f, 0.045f, 28, 6), Dark, new Vector3(x * (half - 0.035f), wr, z));
                    else
                        ProcMesh.Rod("Arm", body, new Vector3(x * 0.2f, ride + 0.15f, z), new Vector3(x * (rig.track - 0.1f), wr, z), 0.025f, Dark);
                }
            for (int x = -1; x <= 1; x += 2) Flame(rig, new Vector3(x * half * 0.42f, ride + 0.2f, back - 0.05f));
            rig.seat = new Vector3(0, ride + 0.2f, 0);
        }

        static void Bike(VehicleRig rig, VehicleSpec spec, Owned owned)
        {
            BodyShape s = spec.Body;
            Transform v = rig.body;
            Material paint = Paint(owned.paint);
            float wr = s.WheelRadius, fz = s.Length / 2 - wr, rz = -s.Length / 2 + wr;
            bool faired = spec.Category != Category.NormalBike;
            rig.wheelRadius = wr; rig.frontZ = fz; rig.rearZ = rz; rig.track = 0.1f;
            Transform steer = ProcMesh.Joint("Steer", rig.transform, new Vector3(0, 0.86f, fz - 0.2f));
            rig.steering.Add(steer);
            Wheel(rig, steer, new Vector3(0, wr - 0.86f, 0.2f), wr, faired ? 0.13f : 0.1f, owned.rims, 1);
            Wheel(rig, rig.transform, new Vector3(0, wr, rz), wr, faired ? 0.19f : 0.11f, owned.rims, -1);
            for (int x = -1; x <= 1; x += 2)
            {
                ProcMesh.Rod("Fork", steer, new Vector3(0.09f * x, wr - 0.86f, 0.2f), new Vector3(0.09f * x, 0.08f, -0.03f), faired ? 0.034f : 0.024f, Chrome);
                ProcMesh.Rod("Bar", steer, new Vector3(0, 0.1f, -0.04f), new Vector3(0.34f * x, faired ? 0.08f : 0.18f, -0.1f), 0.016f, Dark);
                ProcMesh.Rod("Swing arm", v, new Vector3(0.1f * x, wr, rz), new Vector3(0.1f * x, 0.42f, -0.12f), 0.03f, Chrome);
                ProcMesh.Part("Side", v, ProcMesh.Ellipsoid(new Vector3(0.03f, 0.12f, 0.24f)), paint, new Vector3(0.11f * x, 0.58f, -0.22f));
            }
            ProcMesh.Part("Mudguard", steer, ProcMesh.Ellipsoid(new Vector3(0.08f, 0.04f, 0.25f)), paint, new Vector3(0, wr * 2 - 0.82f, 0.2f));
            ProcMesh.Part("Lamp", steer, ProcMesh.Ellipsoid(new Vector3(0.09f, 0.055f, 0.04f)), Kit.Neon(new Color(0.85f, 0.95f, 1f), 2.5f), new Vector3(0, 0.0f, 0.16f));
            ProcMesh.Rod("Down tube", v, new Vector3(0, 0.9f, fz - 0.21f), new Vector3(0, 0.34f, 0.18f), 0.035f, Dark);
            ProcMesh.Rod("Spine", v, new Vector3(0, 0.88f, fz - 0.22f), new Vector3(0, 0.66f, -0.45f), 0.035f, Dark);
            ProcMesh.Part("Engine", v, ProcMesh.Box(new Vector3(0.24f, 0.26f, 0.36f)), Chrome, new Vector3(0, 0.42f, 0.02f));
            for (int i = 0; i < 4; i++)
                ProcMesh.Part("Fin", v, ProcMesh.Tube(0.12f, 0.12f, 0, 0.01f), Dark, new Vector3(0, 0.54f + i * 0.03f, 0.13f), Quaternion.Euler(22, 0, 0));
            ProcMesh.Rod("Pipe", v, new Vector3(0.12f, 0.4f, 0.2f), new Vector3(0.19f, 0.26f, -0.1f), 0.028f, Chrome);
            ProcMesh.Rod("Silencer", v, new Vector3(0.19f, 0.26f, -0.1f), new Vector3(0.21f, faired ? 0.55f : 0.34f, rz - 0.15f), 0.06f, Chrome);
            ProcMesh.Part("Tank", v, ProcMesh.Ellipsoid(new Vector3(0.16f, s.Height * 0.2f, 0.3f), 24, 14), paint, new Vector3(0, 0.82f, 0.14f), Quaternion.Euler(-9, 0, 0));
            ProcMesh.Part("Seat", v, ProcMesh.Ellipsoid(new Vector3(0.12f, 0.055f, 0.34f), 20, 10), Dark, new Vector3(0, 0.75f, -0.28f));
            Loft("Tail", v, paint, Sec(rz - 0.2f, 0.8f, faired ? 0.9f : 0.84f, 0.03f, 0.02f), Sec(rz + 0.15f, 0.7f, 0.84f, 0.1f, 0.07f), Sec(-0.38f, 0.6f, 0.74f, 0.12f, 0.1f));
            if (faired)
            {
                Loft("Fairing", v, paint, Sec(-0.02f, 0.36f, 0.72f, 0.17f, 0.15f), Sec(0.3f, 0.34f, 0.92f, 0.22f, 0.16f), Sec(fz - 0.18f, 0.62f, 1.03f, 0.2f, 0.12f), Sec(fz + 0.02f, 0.78f, 0.94f, 0.08f, 0.04f));
                ProcMesh.Part("Screen", v, ProcMesh.Ellipsoid(new Vector3(0.13f, 0.1f, 0.03f)), Glass, new Vector3(0, 1.1f, fz - 0.16f), Quaternion.Euler(-35, 0, 0));
            }
            ProcMesh.Part("Tail lamp", v, ProcMesh.Box(new Vector3(0.1f, 0.04f, 0.03f)), Kit.Neon(new Color(1f, 0.05f, 0.1f), 1.5f), new Vector3(0, 0.82f, rz - 0.2f));
            rig.brakeLights.Add(ProcMesh.Part("Brake", v, ProcMesh.Box(new Vector3(0.12f, 0.06f, 0.035f)), Kit.Neon(new Color(1f, 0.05f, 0.05f), 6f), new Vector3(0, 0.82f, rz - 0.21f)).gameObject);
            if (owned.spoiler > 0) ProcMesh.Part("Winglets", v, ProcMesh.Box(new Vector3(0.52f, 0.018f, 0.09f)), Dark, new Vector3(0, 0.8f, fz - 0.14f));
            Flame(rig, new Vector3(0.21f, faired ? 0.55f : 0.34f, rz - 0.22f));
            rig.seat = new Vector3(0, 0.73f, -0.24f);
        }

        static void Flame(VehicleRig rig, Vector3 at)
        {
            Transform f = ProcMesh.Joint("Nitro", rig.transform, at);
            ProcMesh.Part("Core", f, ProcMesh.Limb(0.075f, 0.012f, 0.6f, 10), Kit.Neon(new Color(0.2f, 0.65f, 1f), 7f), Vector3.zero, Quaternion.Euler(-90, 0, 0));
            f.gameObject.SetActive(false);
            rig.flames.Add(f.gameObject);
        }

        static void UnderGlow(VehicleRig rig, VehicleSpec spec, Color colour)
        {
            BodyShape s = spec.Body;
            Material m = Kit.Neon(colour, 5f);
            float y = s.Bike ? 0.28f : s.Ride, half = s.Bike ? 0.13f : s.Width / 2;
            for (int x = -1; x <= 1; x += 2)
                ProcMesh.Part("Neon", rig.body, ProcMesh.Box(new Vector3(0.025f, 0.025f, s.Length * (s.Bike ? 0.35f : 0.55f))), m, new Vector3(x * (half + 0.01f), y + 0.02f, 0));
            Light light = ProcMesh.Joint("Glow", rig.body, new Vector3(0, Mathf.Max(0.12f, y - 0.05f), 0)).gameObject.AddComponent<Light>();
            light.type = LightType.Point; light.color = colour; light.range = 4f; light.intensity = 4f;
        }

        public static TextMesh Label(Transform parent, string text, Vector3 at, float size, Color colour, Quaternion turn)
        {
            var go = new GameObject("Text");
            go.transform.SetParent(parent, false);
            go.transform.localPosition = at;
            go.transform.localRotation = turn;
            var t = go.AddComponent<TextMesh>();
            t.font = Kit.Get.font;
            go.GetComponent<MeshRenderer>().sharedMaterial = Kit.Get.font.material;
            t.text = text; t.fontSize = 64; t.characterSize = size; t.anchor = TextAnchor.MiddleCenter; t.color = colour;
            return t;
        }
    }
}
