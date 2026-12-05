using UnityEngine;

namespace DuoVerse
{
    public class OrbitCamera : MonoBehaviour
    {
        public Transform target;
        public float distance = 4.5f, height = 1.5f, sensitivity = 180f, radius = 0.25f;

        float yaw, pitch = 12f;

        void LateUpdate()
        {
            if (target == null) return;
            Vector2 d = PlayerInput.LookDelta;
            PlayerInput.LookDelta = Vector2.zero;
            yaw += d.x * sensitivity;
            pitch = Mathf.Clamp(pitch - d.y * sensitivity, -10f, 65f);
            Vector3 focus = target.position + Vector3.up * height;
            Vector3 back = Quaternion.Euler(pitch, yaw, 0) * Vector3.back;
            float length = distance;
            RaycastHit hit;
            if (Physics.SphereCast(focus + back * 0.6f, radius, back, out hit, distance - 0.6f)) length = 0.6f + hit.distance;
            transform.position = focus + back * length;
            transform.rotation = Quaternion.LookRotation(focus - transform.position);
        }
    }
}
