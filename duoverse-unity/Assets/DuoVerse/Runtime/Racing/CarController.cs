using DuoVerse.Core.Racing;
using UnityEngine;

namespace DuoVerse
{
    public struct DriveInput { public float Steer, Throttle; public bool Brake, Drift, Nitro; }

    /// <summary>Arcade driving for any catalog vehicle: grip, drifting, nitro, damage and
    /// limits all come from the vehicle's statistics and upgrades.</summary>
    [RequireComponent(typeof(Rigidbody))]
    public class CarController : MonoBehaviour
    {
        public VehicleRig rig;
        public Performance perf;
        public DriveInput input;
        public bool locked;
        public float speedScale = 1f, boost = 1f, boostLeft;

        public float Forward { get; private set; }
        public float Side { get; private set; }
        public float NitroLeft { get; private set; }
        public float Health { get; private set; }
        public bool Boosting { get; private set; }
        public float Metres { get; private set; }
        public readonly DriftMeter drift = new DriftMeter();
        Rigidbody body;
        public Rigidbody Body { get { if (body == null) body = GetComponent<Rigidbody>(); return body; } }

        float lean;

        public static CarController Create(VehicleSpec spec, Owned owned, Vector3 at, Quaternion facing)
        {
            VehicleRig rig = VehicleFactory.Build(spec, owned, null);
            GameObject go = rig.gameObject;
            go.transform.SetPositionAndRotation(at, facing);
            var slick = new PhysicsMaterial("Slick") { dynamicFriction = 0, staticFriction = 0, frictionCombine = PhysicsMaterialCombine.Minimum };
            BodyShape s = spec.Body;
            float wr = rig.wheelRadius;
            int across = s.Bike ? 1 : 2;
            for (int end = 0; end < 2; end++)
                for (int x = 0; x < across; x++)
                {
                    var c = go.AddComponent<SphereCollider>();
                    c.radius = wr;
                    c.center = new Vector3(across == 1 ? 0 : (x == 0 ? -1 : 1) * Mathf.Max(0.1f, s.Width / 2 - wr), wr, end == 0 ? rig.frontZ : rig.rearZ);
                    c.sharedMaterial = slick;
                }
            var box = go.AddComponent<BoxCollider>();
            float bottom = s.Bike ? 0.5f : s.Ride + 0.2f, top = s.Bike ? 1.1f : s.Ride + s.Height + s.CabinHeight;
            box.center = new Vector3(0, (bottom + top) / 2, 0);
            box.size = new Vector3(s.Bike ? 0.45f : s.Width, Mathf.Max(0.3f, top - bottom), s.Length);
            box.sharedMaterial = slick;
            var car = go.AddComponent<CarController>();
            car.rig = rig;
            car.perf = Rules.Perform(spec, owned);
            car.Body.mass = s.Bike ? 200f : s.Width > 2.5f ? 3000f : 1300f;
            car.Body.centerOfMass = new Vector3(0, wr, 0);
            car.Health = car.perf.Durability;
            car.NitroLeft = 1f;
            go.AddComponent<EngineAudio>().car = car;
            return car;
        }

        void Awake()
        {
            Body.constraints = RigidbodyConstraints.FreezeRotationX | RigidbodyConstraints.FreezeRotationZ;
            Body.interpolation = RigidbodyInterpolation.Interpolate;
            Body.collisionDetectionMode = CollisionDetectionMode.ContinuousDynamic;
        }

        void FixedUpdate()
        {
            float dt = Time.fixedDeltaTime;
            DriveInput i = locked ? new DriveInput { Brake = true } : input;
            Vector3 v = Body.linearVelocity;
            float along = Vector3.Dot(v, transform.forward), side = Vector3.Dot(v, transform.right);

            Boosting = i.Nitro && NitroLeft > 0.02f && along > 2f;
            NitroLeft = Boosting ? Mathf.Max(0, NitroLeft - dt / perf.NitroSeconds) : Mathf.Min(1, NitroLeft + dt * (i.Drift && Mathf.Abs(side) > 3 ? 0.16f : 0.05f));
            boostLeft = Mathf.Max(0, boostLeft - dt);
            float push = (Boosting ? perf.NitroBoost : 1f) * (boostLeft > 0 ? boost : 1f);
            float top = perf.TopSpeed * speedScale * push * (Health <= 0 ? 0.55f : 1f);

            if (i.Brake) along = Mathf.MoveTowards(along, 0, perf.Braking * dt);
            else if (i.Throttle > 0.05f || Boosting)
            {
                float want = top * Mathf.Max(i.Throttle, Boosting ? 1 : 0);
                float pull = perf.Acceleration * push * Mathf.Lerp(1f, 0.35f, Mathf.Clamp01(along / Mathf.Max(1, top)));
                along = Mathf.MoveTowards(along, want, (along > want ? perf.Braking * 0.35f : pull) * dt);
            }
            else if (i.Throttle < -0.05f)
                along = Mathf.MoveTowards(along, along > 0.5f ? 0 : -8f, (along > 0.5f ? perf.Braking : perf.Acceleration * 0.5f) * dt);
            else along = Mathf.MoveTowards(along, 0, 2f * dt);

            float grip = perf.Grip * (i.Drift ? 0.22f : 1f);
            side *= Mathf.Exp(-grip * dt);
            Body.linearVelocity = transform.forward * along + transform.right * side + Vector3.up * v.y;

            float authority = Mathf.Clamp(along / 7f, -1f, 1f) / (1f + Mathf.Abs(along) / 75f);
            float turn = i.Steer * perf.TurnRate * (i.Drift ? 1.45f : 1f) * authority;
            Body.angularVelocity = Vector3.up * turn * Mathf.Deg2Rad;
            // Sliding: part of the old direction of travel is kept while the nose turns in.
            if (i.Drift && Mathf.Abs(along) > 8f) Body.linearVelocity -= transform.right * (i.Steer * Mathf.Abs(along) * 0.9f * dt * Mathf.Sign(along));

            Forward = along; Side = Vector3.Dot(Body.linearVelocity, transform.right);
            drift.Step(Forward, Side, dt);
            Metres += Mathf.Abs(along) * dt;

            if (transform.position.y < -40f) Recover(transform.position + Vector3.up * 60f, transform.rotation);
        }

        void Update()
        {
            if (rig == null) return;
            rig.Animate(Forward, input.Steer, !locked && (input.Brake || input.Throttle < -0.05f && Forward > 1f), Boosting);
            float roll = rig.spec.Body.Bike ? -input.Steer * Mathf.Clamp01(Mathf.Abs(Forward) / 15f) * 30f : input.Steer * Mathf.Clamp01(Mathf.Abs(Forward) / 30f) * 3f;
            lean = Mathf.Lerp(lean, roll, 1 - Mathf.Exp(-8 * Time.deltaTime));
            rig.body.localRotation = Quaternion.Euler(0, 0, lean);
        }

        void OnCollisionEnter(Collision c)
        {
            float hit = c.relativeVelocity.magnitude;
            if (hit > 6f && Mathf.Abs(c.GetContact(0).normal.y) < 0.5f) Health = Mathf.Max(0, Health - (hit - 6f) * 1.5f);
        }

        public void Recover(Vector3 at, Quaternion facing)
        {
            Body.linearVelocity = Vector3.zero;
            Body.angularVelocity = Vector3.zero;
            transform.SetPositionAndRotation(at, facing);
            Body.position = at; Body.rotation = facing;
        }
    }

    /// <summary>Engine note synthesised from the vehicle's own voice settings.</summary>
    public class EngineAudio : MonoBehaviour
    {
        public CarController car;
        public bool player;

        AudioSource source;

        void Start()
        {
            EngineVoice e = car.rig.spec.Engine;
            const int rate = 22050;
            float[] d = new float[rate];
            var random = new System.Random(car.rig.spec.Id.Length * 977 + (int)(e.IdleHz * 100));
            float noise = 0;
            float fire = Mathf.Round(e.IdleHz);
            for (int i = 0; i < d.Length; i++)
            {
                float t = (float)i / rate;
                if (e.Electric)
                {
                    d[i] = 0.35f * Mathf.Sin(2 * Mathf.PI * fire * 2 * t) + 0.25f * e.Whine * Mathf.Sin(2 * Mathf.PI * fire * 7 * t) + 0.08f * Mathf.Sin(2 * Mathf.PI * fire * 11 * t);
                    continue;
                }
                float cycle = Mathf.Repeat(t * fire, 1f);
                noise += ((float)random.NextDouble() * 2 - 1 - noise) * (0.1f + 0.35f * e.Rasp);
                float body = Mathf.Sin(2 * Mathf.PI * fire * 2 * t) + 0.5f * Mathf.Sin(2 * Mathf.PI * fire * Mathf.Min(e.Cylinders, 8) * t);
                d[i] = Mathf.Exp(-cycle * (3f + e.Cylinders * 0.35f)) * (0.35f * body + 0.8f * e.Rasp * noise) + 0.15f * body * 0.6f + e.Whine * 0.07f * Mathf.Sin(2 * Mathf.PI * fire * 13 * t);
            }
            var clip = AudioClip.Create("Engine", d.Length, 1, rate, false);
            clip.SetData(d, 0);
            source = gameObject.AddComponent<AudioSource>();
            source.clip = clip; source.loop = true; source.volume = 0;
            source.spatialBlend = player ? 0f : 1f; source.maxDistance = 70f; source.rolloffMode = AudioRolloffMode.Linear;
            source.Play();
        }

        void Update()
        {
            if (source == null) return;
            source.spatialBlend = player ? 0f : 1f;
            float speed = Mathf.Abs(car.Forward), top = Mathf.Max(1, car.perf.TopSpeed);
            float gears = car.rig.spec.Engine.Electric ? 1 : 5;
            float g = Mathf.Min(Mathf.Floor(speed / top * gears), gears - 1);
            float within = Mathf.Clamp01(speed / top * gears - g);
            float pitch = car.rig.spec.Engine.Electric ? 0.7f + speed / top * 2.2f : 0.85f + within * 0.95f + g * 0.14f;
            if (car.Boosting) pitch *= 1.18f;
            source.pitch = Mathf.Lerp(source.pitch, pitch, 8 * Time.deltaTime);
            float wanted = (player ? 0.28f : 0.45f) + 0.22f * Mathf.Abs(car.input.Throttle);
            source.volume = Mathf.MoveTowards(source.volume, wanted * GameState.Effects, Time.deltaTime * 2);
        }
    }

    public class ChaseCamera : MonoBehaviour
    {
        public CarController car;
        public int mode;

        float shake;

        public void Next() { mode = (mode + 1) % 3; GameState.Career.Data.settings.camera = mode; GameState.Save(); }

        void LateUpdate()
        {
            if (car == null) return;
            Transform t = car.transform;
            BodyShape s = car.rig.spec.Body;
            Camera cam = GetComponent<Camera>();
            float fast = Mathf.Clamp01(Mathf.Abs(car.Forward) / 70f);
            cam.fieldOfView = Mathf.Lerp(cam.fieldOfView, 60f + fast * 14f + (car.Boosting ? 10f : 0), 6 * Time.deltaTime);
            if (mode == 2)
            {
                transform.position = t.TransformPoint(new Vector3(0, s.Bike ? 1.5f : s.Ride + s.Height + s.CabinHeight + 0.15f, s.Bike ? 0.25f : 0.1f));
                transform.rotation = t.rotation * Quaternion.Euler(4, 0, 0);
                return;
            }
            float back = (mode == 0 ? 2.9f : 6f) + s.Length * 0.55f, up = (mode == 0 ? 1.45f : 2.8f) + s.Ride + s.Height * 0.6f;
            Vector3 heading = t.forward;
            Vector3 v = car.Body.linearVelocity; v.y = 0;
            if (v.magnitude > 8f && car.Forward > 0) heading = Vector3.Slerp(t.forward, v.normalized, 0.5f);
            Vector3 focus = t.position + Vector3.up * (0.9f + s.Ride);
            Vector3 want = t.position - heading * back + Vector3.up * up;
            RaycastHit hit;
            Vector3 dir = want - focus;
            if (Physics.Raycast(focus, dir.normalized, out hit, dir.magnitude, ~0, QueryTriggerInteraction.Ignore) && hit.rigidbody == null) want = hit.point - dir.normalized * 0.3f;
            transform.position = Vector3.Lerp(transform.position, want, 1 - Mathf.Exp(-9 * Time.deltaTime));
            shake = Mathf.Lerp(shake, car.Boosting ? 0.045f : 0, 5 * Time.deltaTime);
            transform.rotation = Quaternion.LookRotation(focus + heading * 2f - transform.position + Random.insideUnitSphere * shake);
        }
    }
}
