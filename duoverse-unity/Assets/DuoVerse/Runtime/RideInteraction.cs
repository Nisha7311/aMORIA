using UnityEngine;

namespace DuoVerse
{
    /// <summary>USE gets into or onto a nearby vehicle, or out once it is nearly stopped.
    /// Distance and drifts driven here count toward missions.</summary>
    public class RideInteraction : MonoBehaviour
    {
        public ThirdPersonCharacter rider;
        public CarController bike;
        public OrbitCamera view;
        public TouchControls controls;
        public float reach = 3.4f;

        ChaseCamera chase;
        bool riding;

        public bool Riding { get { return riding; } }
        float counted, savedAt;
        int countedDrifts;

        void Update()
        {
            if (bike == null) return;
            if (PlayerInput.TakeUse() || Input.GetKeyDown(KeyCode.E) || Input.GetKeyDown(KeyCode.JoystickButton2))
            {
                if (riding) Dismount(); else Mount();
            }
            if (!riding) return;
            bike.input = DriveControls.Read();
            if (DriveControls.CameraPressed) NextCamera();
            if (Time.time - savedAt > 5f) Bank();
        }

        public void NextCamera() { if (chase != null && riding) chase.Next(); }

        void Bank()
        {
            savedAt = Time.time;
            GameState.Career.Drove(bike.Metres - counted, bike.drift.Drifts - countedDrifts);
            counted = bike.Metres; countedDrifts = bike.drift.Drifts;
            GameState.Save();
        }

        public void Leave()
        {
            if (bike != null) Bank();
            GameState.HubScreen = Online.Room != null ? "Multiplayer" : "Home";
            GameState.Go(GameState.HubScene);
        }

        void OnApplicationPause(bool paused) { if (paused && bike != null) Bank(); }

        void Mount()
        {
            if (Vector3.Distance(rider.transform.position, bike.transform.position) > reach) return;
            rider.enabled = false;
            rider.GetComponent<CharacterController>().enabled = false;
            if (bike.rig.spec.IsBike)
            {
                rider.transform.SetParent(bike.rig.body, false);
                rider.transform.localPosition = bike.rig.seat;
                rider.transform.localRotation = Quaternion.identity;
                rider.SetRiding(true);
            }
            else rider.gameObject.SetActive(false);
            riding = true;
            bike.locked = false;
            bike.GetComponent<EngineAudio>().player = true;
            view.enabled = false;
            if (chase == null) chase = view.gameObject.AddComponent<ChaseCamera>();
            chase.car = bike; chase.enabled = true; chase.mode = GameState.Career.Data.settings.camera;
            controls.Driving(true);
        }

        void Dismount()
        {
            if (bike.Body.linearVelocity.magnitude > 2f) return;
            Vector3 spot;
            if (!FreeSpot(out spot)) return;
            Bank();
            riding = false;
            bike.locked = true;
            bike.input = new DriveInput();
            bike.GetComponent<EngineAudio>().player = false;
            rider.gameObject.SetActive(true);
            rider.transform.SetParent(null, true);
            rider.transform.position = spot;
            rider.transform.rotation = Quaternion.Euler(0, bike.transform.eulerAngles.y, 0);
            rider.GetComponent<CharacterController>().enabled = true;
            rider.enabled = true;
            rider.SetRiding(false);
            chase.enabled = false;
            view.GetComponent<Camera>().fieldOfView = 62f;
            view.enabled = true;
            view.target = rider.transform;
            controls.Driving(false);
        }

        /// <summary>Left, right, then behind: never put the rider inside a wall.</summary>
        bool FreeSpot(out Vector3 spot)
        {
            Transform t = bike.transform;
            float side = bike.rig.spec.Body.Width / 2 + 0.8f;
            foreach (Vector3 dir in new[] { -t.right * side, t.right * side, -t.forward * (bike.rig.spec.Body.Length / 2 + 0.9f) })
            {
                spot = t.position + dir + Vector3.up * 0.2f;
                if (!Physics.CheckCapsule(spot + Vector3.up * 0.45f, spot + Vector3.up * 1.45f, 0.28f)) return true;
            }
            spot = Vector3.zero;
            return false;
        }
    }
}
