using UnityEngine;

namespace DuoVerse
{
    /// <summary>Single-body motorcycle handling: kept upright by constraint, with the lean
    /// applied to the visual model only. Tuning values are untested starting points.</summary>
    [RequireComponent(typeof(Rigidbody))]
    public class MotorcycleController : MonoBehaviour
    {
        public Transform visual;
        public Light headlight;
        public Renderer brakeLight;
        public float maxForward = 22f, maxReverse = 2f, acceleration = 6f, braking = 12f;
        public float turnRate = 75f, grip = 8f, maxLean = 32f;

        public bool Ridden { get; set; }

        Rigidbody body;

        void Awake()
        {
            body = GetComponent<Rigidbody>();
            body.constraints = RigidbodyConstraints.FreezeRotationX | RigidbodyConstraints.FreezeRotationZ;
            body.interpolation = RigidbodyInterpolation.Interpolate;
            body.collisionDetectionMode = CollisionDetectionMode.ContinuousDynamic;
        }

        void FixedUpdate()
        {
            Vector2 s = Ridden ? PlayerInput.Stick : Vector2.zero;
            bool stopping = !Ridden || PlayerInput.Brake;
            Vector3 v = body.linearVelocity;
            float along = Vector3.Dot(v, transform.forward);
            float side = Vector3.Dot(v, transform.right);

            if (stopping) along = Mathf.MoveTowards(along, 0, braking * Time.fixedDeltaTime);
            else if (s.y > 0.1f) along = Mathf.MoveTowards(along, maxForward * s.y, acceleration * Time.fixedDeltaTime);
            else if (s.y < -0.1f) along = Mathf.MoveTowards(along, along > 0.2f ? 0 : -maxReverse, (along > 0.2f ? braking : acceleration) * Time.fixedDeltaTime);
            else along = Mathf.MoveTowards(along, 0, 1.2f * Time.fixedDeltaTime);
            side = Mathf.MoveTowards(side, 0, grip * Time.fixedDeltaTime * (1 + Mathf.Abs(side)));

            body.linearVelocity = transform.forward * along + transform.right * side + Vector3.up * v.y;
            float turn = s.x * turnRate * Mathf.Clamp(along / 5f, -1f, 1f);
            body.angularVelocity = Vector3.up * turn * Mathf.Deg2Rad;

            if (visual != null)
            {
                float lean = -Mathf.Atan(along * turn * Mathf.Deg2Rad / 9.81f) * Mathf.Rad2Deg;
                visual.localRotation = Quaternion.Slerp(visual.localRotation, Quaternion.Euler(0, 0, Mathf.Clamp(lean, -maxLean, maxLean)), 0.15f);
            }
            if (brakeLight != null) brakeLight.enabled = Ridden && (PlayerInput.Brake || (s.y < -0.1f && along > 0.2f));
            if (headlight != null) headlight.enabled = Ridden;
        }
    }
}
