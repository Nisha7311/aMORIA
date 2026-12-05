using UnityEngine;

namespace DuoVerse
{
    /// <summary>Commuter motorcycle built in code (original geometry, no brand). It
    /// stands in until a licensed model is chosen.</summary>
    [RequireComponent(typeof(MotorcycleController))]
    public class MotorcycleModel : MonoBehaviour
    {
        public Material paint, rubber, metal, seatCover, lamp, tailLamp;

        const float Radius = 0.31f;

        Transform steering, frontWheel, rearWheel;
        MotorcycleController controller;
        Rigidbody body;

        void Awake() { Assemble(); }

        public void Assemble()
        {
            if (steering != null) return;
            controller = GetComponent<MotorcycleController>();
            body = GetComponent<Rigidbody>();
            Transform v = ProcMesh.Joint("Visual", transform, Vector3.zero);
            controller.visual = v;

            rearWheel = Wheel("Rear wheel", v, new Vector3(0, Radius, -0.64f));
            steering = ProcMesh.Joint("Steering", v, new Vector3(0, 0.86f, 0.44f));
            frontWheel = Wheel("Front wheel", steering, new Vector3(0, Radius - 0.86f, 0.24f));
            for (int s = -1; s <= 1; s += 2)
            {
                ProcMesh.Rod("Fork", steering, new Vector3(0.09f * s, Radius - 0.86f, 0.24f), new Vector3(0.09f * s, 0.1f, -0.03f), 0.024f, metal);
                ProcMesh.Rod("Handlebar", steering, new Vector3(0, 0.13f, -0.04f), new Vector3(0.34f * s, 0.17f, -0.1f), 0.014f, metal);
                ProcMesh.Rod("Grip", steering, new Vector3(0.25f * s, 0.163f, -0.085f), new Vector3(0.36f * s, 0.172f, -0.105f), 0.021f, rubber);
                ProcMesh.Rod("Mirror stalk", steering, new Vector3(0.2f * s, 0.16f, -0.075f), new Vector3(0.27f * s, 0.32f, -0.08f), 0.006f, metal);
                ProcMesh.Part("Mirror", steering, ProcMesh.Ellipsoid(new Vector3(0.055f, 0.035f, 0.012f)), metal, new Vector3(0.28f * s, 0.33f, -0.08f));
                ProcMesh.Rod("Swing arm", v, new Vector3(0.1f * s, Radius, -0.64f), new Vector3(0.1f * s, 0.4f, -0.12f), 0.025f, metal);
                ProcMesh.Rod("Rear shock", v, new Vector3(0.12f * s, Radius + 0.03f, -0.6f), new Vector3(0.12f * s, 0.72f, -0.42f), 0.022f, metal);
                ProcMesh.Rod("Foot peg", v, new Vector3(0.1f * s, 0.34f, -0.02f), new Vector3(0.24f * s, 0.34f, -0.02f), 0.014f, rubber);
                ProcMesh.Part("Side panel", v, ProcMesh.Ellipsoid(new Vector3(0.025f, 0.11f, 0.2f)), paint, new Vector3(0.11f * s, 0.6f, -0.25f));
            }
            ProcMesh.Part("Front mudguard", steering, ProcMesh.Ellipsoid(new Vector3(0.08f, 0.035f, 0.24f)), paint, new Vector3(0, -0.2f, 0.24f));
            ProcMesh.Part("Headlight shell", steering, ProcMesh.Ellipsoid(new Vector3(0.12f, 0.1f, 0.11f)), paint, new Vector3(0, 0.05f, 0.1f));
            ProcMesh.Part("Headlight lens", steering, ProcMesh.Ellipsoid(new Vector3(0.082f, 0.068f, 0.025f)), lamp, new Vector3(0, 0.05f, 0.2f));
            Light beam = ProcMesh.Joint("Beam", steering, new Vector3(0, 0.05f, 0.25f)).gameObject.AddComponent<Light>();
            beam.type = LightType.Spot; beam.range = 28f; beam.spotAngle = 65f; beam.intensity = 25f;
            beam.color = new Color(1f, 0.95f, 0.82f);
            beam.transform.localRotation = Quaternion.Euler(8f, 0, 0);
            beam.enabled = false;
            controller.headlight = beam;

            ProcMesh.Rod("Down tube", v, new Vector3(0, 0.92f, 0.43f), new Vector3(0, 0.34f, 0.2f), 0.035f, metal);
            ProcMesh.Rod("Spine tube", v, new Vector3(0, 0.9f, 0.42f), new Vector3(0, 0.66f, -0.5f), 0.032f, metal);
            ProcMesh.Part("Engine", v, ProcMesh.Box(new Vector3(0.2f, 0.22f, 0.3f)), metal, new Vector3(0, 0.4f, 0.03f));
            ProcMesh.Part("Cylinder", v, ProcMesh.Tube(0.09f, 0.075f, 0, 0.17f), metal, new Vector3(0, 0.45f, 0.14f), Quaternion.Euler(25, 0, 0));
            for (int i = 0; i < 4; i++)
                ProcMesh.Part("Cooling fin", v, ProcMesh.Tube(0.11f, 0.11f, 0, 0.008f), metal, new Vector3(0, 0.49f + i * 0.03f, 0.159f + i * 0.014f), Quaternion.Euler(25, 0, 0));
            ProcMesh.Rod("Exhaust pipe", v, new Vector3(0.1f, 0.42f, 0.2f), new Vector3(0.17f, 0.25f, -0.05f), 0.022f, metal);
            ProcMesh.Rod("Silencer", v, new Vector3(0.17f, 0.25f, -0.05f), new Vector3(0.19f, 0.34f, -0.85f), 0.05f, metal);
            ProcMesh.Part("Fuel tank", v, ProcMesh.Ellipsoid(new Vector3(0.15f, 0.13f, 0.27f), 24, 14), paint, new Vector3(0, 0.8f, 0.17f), Quaternion.Euler(-7, 0, 0));
            ProcMesh.Part("Tank cap", v, ProcMesh.Tube(0.04f, 0.035f, 0, 0.025f), metal, new Vector3(0, 0.915f, 0.2f));
            ProcMesh.Part("Seat", v, ProcMesh.Ellipsoid(new Vector3(0.12f, 0.055f, 0.38f), 20, 10), seatCover, new Vector3(0, 0.74f, -0.3f));
            ProcMesh.Part("Tail", v, ProcMesh.Ellipsoid(new Vector3(0.105f, 0.07f, 0.2f)), paint, new Vector3(0, 0.68f, -0.62f), Quaternion.Euler(-8, 0, 0));
            ProcMesh.Part("Rear mudguard", v, ProcMesh.Ellipsoid(new Vector3(0.085f, 0.03f, 0.2f)), rubber, new Vector3(0, 0.62f, -0.76f), Quaternion.Euler(-28, 0, 0));
            ProcMesh.Part("Tail lamp", v, ProcMesh.Box(new Vector3(0.1f, 0.045f, 0.025f)), seatCover, new Vector3(0, 0.67f, -0.82f));
            Transform glow = ProcMesh.Part("Brake glow", v, ProcMesh.Box(new Vector3(0.105f, 0.05f, 0.03f)), tailLamp, new Vector3(0, 0.67f, -0.825f));
            controller.brakeLight = glow.GetComponent<Renderer>();
            controller.brakeLight.enabled = false;
            ProcMesh.Part("Number plate", v, ProcMesh.Box(new Vector3(0.18f, 0.09f, 0.008f)), lamp, new Vector3(0, 0.55f, -0.87f), Quaternion.Euler(12, 0, 0));
        }

        Transform Wheel(string name, Transform parent, Vector3 position)
        {
            Transform w = ProcMesh.Joint(name, parent, position);
            ProcMesh.Part("Tyre", w, ProcMesh.Wheel(Radius - 0.05f, 0.05f), rubber, Vector3.zero);
            ProcMesh.Part("Rim", w, ProcMesh.Wheel(Radius - 0.11f, 0.017f), metal, Vector3.zero);
            ProcMesh.Rod("Hub", w, new Vector3(-0.07f, 0, 0), new Vector3(0.07f, 0, 0), 0.05f, metal);
            for (int i = 0; i < 6; i++)
                ProcMesh.Rod("Spoke", w, Vector3.zero, Quaternion.Euler(i * 60, 0, 0) * Vector3.up * (Radius - 0.11f), 0.012f, metal);
            return w;
        }

        void LateUpdate()
        {
            float along = Vector3.Dot(body.linearVelocity, transform.forward);
            float roll = along / Radius * Mathf.Rad2Deg * Time.deltaTime;
            rearWheel.Rotate(roll, 0, 0, Space.Self);
            frontWheel.Rotate(roll, 0, 0, Space.Self);
            float steer = controller.Ridden ? PlayerInput.Stick.x * Mathf.Lerp(32f, 8f, Mathf.Abs(along) / 18f) : 0;
            steering.localRotation = Quaternion.Slerp(steering.localRotation, Quaternion.Euler(0, steer, 0), 1 - Mathf.Exp(-10 * Time.deltaTime));
        }
    }
}
