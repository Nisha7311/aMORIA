using UnityEngine;

namespace DuoVerse
{
    /// <summary>Jointed developer character in shirt and veshti, built and animated in
    /// code. It stands in until a licensed, skinned character model is chosen.</summary>
    public class HumanoidBody : MonoBehaviour
    {
        public Material skin, hair, shirt, veshti, border, footwear;
        public bool wrapped = true;

        [HideInInspector] public float speed;
        [HideInInspector] public bool grounded = true, riding, crouching;

        const float HipHeight = 0.93f, Thigh = 0.43f, Shin = 0.42f, UpperArm = 0.29f, Forearm = 0.26f;

        Transform hips, spine, head, drape;
        readonly Transform[] leg = new Transform[2], knee = new Transform[2], arm = new Transform[2], elbow = new Transform[2];
        float phase, blendRide, blendCrouch, blendAir;

        void Awake() { Assemble(); }

        public void Assemble()
        {
            if (hips != null) return;
            hips =ProcMesh.Joint("Hips", transform, new Vector3(0, HipHeight, 0));
            ProcMesh.Part("Waist", hips, ProcMesh.Tube(0.16f, 0.14f, -0.12f, 0.08f, 0.72f), veshti, Vector3.zero);
            drape = ProcMesh.Part("Drape", hips, ProcMesh.Tube(0.14f, 0.162f, -0.8f, 0f, 0.74f), veshti, Vector3.zero);
            ProcMesh.Part("Drape border", drape, ProcMesh.Tube(0.144f, 0.145f, -0.8f, -0.74f, 0.75f), border, Vector3.zero);
            drape.gameObject.SetActive(wrapped);
            ProcMesh.Part("Waist band", hips, ProcMesh.Tube(0.145f, 0.143f, 0.06f, 0.1f, 0.74f), border, Vector3.zero);

            spine = ProcMesh.Joint("Spine", hips, new Vector3(0, 0.08f, 0));
            ProcMesh.Part("Torso", spine, ProcMesh.Tube(0.14f, 0.18f, 0, 0.36f, 0.64f), shirt, Vector3.zero);
            ProcMesh.Part("Shoulders", spine, ProcMesh.Ellipsoid(new Vector3(0.19f, 0.11f, 0.115f)), shirt, new Vector3(0, 0.37f, 0));
            ProcMesh.Part("Placket", spine, ProcMesh.Box(new Vector3(0.018f, 0.34f, 0.01f)), border, new Vector3(0, 0.2f, 0.108f), Quaternion.Euler(6, 0, 0));
            ProcMesh.Part("Neck", spine, ProcMesh.Limb(0.05f, 0.047f, 0.09f), skin, new Vector3(0, 0.45f, 0));

            head = ProcMesh.Joint("Head", spine, new Vector3(0, 0.63f, 0.005f));
            ProcMesh.Part("Skull", head, ProcMesh.Ellipsoid(new Vector3(0.092f, 0.118f, 0.1f), 24, 16), skin, Vector3.zero);
            ProcMesh.Part("Hair", head, ProcMesh.Ellipsoid(new Vector3(0.1f, 0.085f, 0.108f), 24, 16), hair, new Vector3(0, 0.052f, -0.014f));
            ProcMesh.Part("Nose", head, ProcMesh.Ellipsoid(new Vector3(0.014f, 0.025f, 0.018f), 8, 6), skin, new Vector3(0, -0.012f, 0.098f));
            ProcMesh.Part("Moustache", head, ProcMesh.Box(new Vector3(0.052f, 0.011f, 0.012f)), hair, new Vector3(0, -0.047f, 0.087f));
            for (int s = -1; s <= 1; s += 2)
            {
                ProcMesh.Part("Eye", head, ProcMesh.Ellipsoid(new Vector3(0.012f, 0.006f, 0.005f), 8, 6), hair, new Vector3(0.032f * s, 0.012f, 0.093f));
                ProcMesh.Part("Brow", head, ProcMesh.Box(new Vector3(0.032f, 0.006f, 0.008f)), hair, new Vector3(0.032f * s, 0.031f, 0.092f));
                ProcMesh.Part("Ear", head, ProcMesh.Ellipsoid(new Vector3(0.01f, 0.025f, 0.016f), 8, 6), skin, new Vector3(0.092f * s, -0.005f, 0));
            }

            for (int i = 0; i < 2; i++)
            {
                float s = i == 0 ? -1 : 1;
                leg[i] = ProcMesh.Joint("Leg", hips, new Vector3(0.082f * s, -0.04f, 0));
                ProcMesh.Part("Veshti thigh", leg[i], ProcMesh.Limb(0.091f, 0.072f, Thigh), veshti, Vector3.zero, Quaternion.Euler(180, 0, 0));
                knee[i] = ProcMesh.Joint("Knee", leg[i], new Vector3(0, -Thigh, 0));
                ProcMesh.Part("Veshti shin", knee[i], ProcMesh.Limb(0.071f, 0.062f, Shin * 0.8f), veshti, Vector3.zero, Quaternion.Euler(180, 0, 0));
                ProcMesh.Part("Border", knee[i], ProcMesh.Tube(0.065f, 0.065f, -Shin * 0.82f, -Shin * 0.77f), border, Vector3.zero);
                ProcMesh.Part("Ankle", knee[i], ProcMesh.Limb(0.045f, 0.035f, Shin * 0.25f), skin, new Vector3(0, -Shin * 0.75f, 0), Quaternion.Euler(180, 0, 0));
                ProcMesh.Part("Foot", knee[i], ProcMesh.Ellipsoid(new Vector3(0.048f, 0.032f, 0.115f)), skin, new Vector3(0, -Shin + 0.01f, 0.055f));
                ProcMesh.Part("Sandal", knee[i], ProcMesh.Box(new Vector3(0.1f, 0.022f, 0.25f)), footwear, new Vector3(0, -Shin - 0.022f, 0.055f));

                arm[i] = ProcMesh.Joint("Arm", spine, new Vector3(0.2f * s, 0.38f, 0));
                ProcMesh.Part("Sleeve", arm[i], ProcMesh.Limb(0.056f, 0.045f, UpperArm * 0.75f), shirt, Vector3.zero, Quaternion.Euler(180, 0, 0));
                ProcMesh.Part("Upper arm", arm[i], ProcMesh.Limb(0.04f, 0.034f, UpperArm), skin, Vector3.zero, Quaternion.Euler(180, 0, 0));
                elbow[i] = ProcMesh.Joint("Elbow", arm[i], new Vector3(0, -UpperArm, 0));
                ProcMesh.Part("Forearm", elbow[i], ProcMesh.Limb(0.035f, 0.024f, Forearm), skin, Vector3.zero, Quaternion.Euler(180, 0, 0));
                ProcMesh.Part("Hand", elbow[i], ProcMesh.Ellipsoid(new Vector3(0.025f, 0.06f, 0.036f), 10, 8), skin, new Vector3(0, -Forearm - 0.05f, 0));
            }
        }

        void LateUpdate()
        {
            float dt = Time.deltaTime;
            blendRide = Mathf.MoveTowards(blendRide, riding ? 1 : 0, dt * 6);
            blendCrouch = Mathf.MoveTowards(blendCrouch, crouching ? 1 : 0, dt * 5);
            blendAir = Mathf.MoveTowards(blendAir, grounded || riding ? 0 : 1, dt * 7);

            float moving = Mathf.Clamp01(speed / 1.2f);
            float running = Mathf.InverseLerp(1.8f, 4.2f, speed);
            // Stride length grows with speed, so the cycle rate rises more slowly.
            phase = Mathf.Repeat(phase + dt * speed / Mathf.Lerp(1.4f, 2.6f, running) * 2 * Mathf.PI, 2 * Mathf.PI);
            float swing = Mathf.Lerp(26f, 46f, running) * moving;
            float breathe = Mathf.Sin(Time.time * 1.7f);

            float hipY = HipHeight + Mathf.Abs(Mathf.Cos(phase)) * Mathf.Lerp(0.025f, 0.06f, running) * moving - 0.02f * moving;
            hipY = Mathf.Lerp(hipY, 0.66f, blendCrouch);
            hips.localPosition = Vector3.Lerp(new Vector3(0, hipY, 0), new Vector3(0, 0.12f, 0), blendRide);

            float lean = 3f * moving + 10f * running + 28f * blendCrouch;
            // The wrapped cloth stretches fore and aft with the stride; seated or crouched,
            // only the cloth on each leg is shown.
            drape.gameObject.SetActive(wrapped && blendRide < 0.1f && blendCrouch < 0.1f && blendAir < 0.3f);
            drape.localScale = new Vector3(1f, 1f, 1f + Mathf.Abs(Mathf.Sin(phase)) * Mathf.Lerp(0.9f, 1.8f, running) * moving);

            spine.localRotation = Quaternion.Euler(Mathf.Lerp(lean + breathe * 0.7f, 22f, blendRide), Mathf.Sin(phase) * 4f * moving * (1 - blendRide), 0);
            head.localRotation = Quaternion.Euler(Mathf.Lerp(-lean * 0.6f, -18f, blendRide), 0, 0);

            for (int i = 0; i < 2; i++)
            {
                float side = i == 0 ? -1 : 1;
                float p = phase + (i == 0 ? 0 : Mathf.PI);
                float thighAngle = -Mathf.Sin(p) * swing;
                float kneeAngle = Mathf.Max(0, Mathf.Cos(p)) * Mathf.Lerp(45f, 95f, running) * moving + 3f;
                thighAngle = Mathf.Lerp(thighAngle, -62f + (i == 0 ? -6 : 6) * moving, blendCrouch);
                kneeAngle = Mathf.Lerp(kneeAngle, 98f, blendCrouch);
                thighAngle = Mathf.Lerp(thighAngle, i == 0 ? -55f : -20f, blendAir);
                kneeAngle = Mathf.Lerp(kneeAngle, i == 0 ? 80f : 45f, blendAir);
                leg[i].localRotation = Quaternion.Euler(Mathf.Lerp(thighAngle, -78f, blendRide), 0, side * 9f * blendRide);
                knee[i].localRotation = Quaternion.Euler(Mathf.Lerp(kneeAngle, 76f, blendRide), 0, 0);

                float armAngle = Mathf.Sin(p) * Mathf.Lerp(20f, 48f, running) * moving;
                float elbowAngle = -(10f + 70f * running);
                armAngle = Mathf.Lerp(armAngle, -75f, blendAir);
                arm[i].localRotation = Quaternion.Euler(Mathf.Lerp(armAngle, -58f, blendRide), 0, side * Mathf.Lerp(7f + breathe * 0.5f, 6f, blendRide));
                elbow[i].localRotation = Quaternion.Euler(Mathf.Lerp(elbowAngle, -32f, blendRide), 0, 0);
            }
        }
    }
}
