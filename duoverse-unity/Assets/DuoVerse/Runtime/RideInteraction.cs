using UnityEngine;

namespace DuoVerse
{
    /// <summary>USE gets on a nearby motorcycle, or off it when nearly stopped.</summary>
    public class RideInteraction : MonoBehaviour
    {
        public ThirdPersonCharacter rider;
        public MotorcycleController bike;
        public OrbitCamera view;
        public Transform seat;
        public float reach = 2.2f;

        void Update()
        {
            if (!PlayerInput.TakeUse()) return;
            if (bike.Ridden) Dismount(); else Mount();
        }

        void Mount()
        {
            if (Vector3.Distance(rider.transform.position, bike.transform.position) > reach) return;
            rider.enabled = false;
            rider.GetComponent<CharacterController>().enabled = false;
            rider.transform.SetParent(seat, false);
            rider.transform.localPosition = Vector3.zero;
            rider.transform.localRotation = Quaternion.identity;
            if (rider.animator != null) rider.animator.SetBool("Riding", true);
            bike.Ridden = true;
            view.target = bike.transform;
        }

        void Dismount()
        {
            if (bike.GetComponent<Rigidbody>().linearVelocity.magnitude > 1.5f) return;
            Vector3 spot;
            if (!FreeSpot(out spot)) return;
            bike.Ridden = false;
            rider.transform.SetParent(null, true);
            rider.transform.position = spot;
            rider.transform.rotation = Quaternion.Euler(0, bike.transform.eulerAngles.y, 0);
            rider.GetComponent<CharacterController>().enabled = true;
            rider.enabled = true;
            if (rider.animator != null) rider.animator.SetBool("Riding", false);
            view.target = rider.transform;
        }

        /// <summary>Left, right, then behind: never put the rider inside a wall.</summary>
        bool FreeSpot(out Vector3 spot)
        {
            Transform t = bike.transform;
            foreach (Vector3 dir in new[] { -t.right, t.right, -t.forward * 1.5f })
            {
                spot = t.position + dir * 1.1f + Vector3.up * 0.1f;
                if (!Physics.CheckCapsule(spot + Vector3.up * 0.45f, spot + Vector3.up * 1.45f, 0.3f)) return true;
            }
            spot = Vector3.zero;
            return false;
        }
    }
}
