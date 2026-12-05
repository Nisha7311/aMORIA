using DuoVerse.Core.Racing;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>Shows the real partner from the positions their phone sends, smoothed and
    /// predicted a little ahead. It is not simulated by this phone and has no contact.</summary>
    public class RemotePlayer : MonoBehaviour
    {
        VehicleRig vehicle;
        HumanoidBody walker;
        string builtFor;
        Vector3 last;
        bool placed;

        public Vector3 Position { get; private set; }
        public bool Visible { get { return placed; } }

        void Build(Peer peer)
        {
            if (vehicle != null) Destroy(vehicle.gameObject);
            if (walker != null) Destroy(walker.gameObject);
            builtFor = peer.look.id + peer.look.paint + peer.name + peer.second;
            vehicle = VehicleFactory.Build(VehicleCatalog.Find(peer.look.id), peer.look, transform);
            bool queen = peer.second;
            Color colour = queen ? new Color(1f, 0.25f, 0.75f) : new Color(0.2f, 0.75f, 1f);
            var go = new GameObject("Partner");
            go.SetActive(false);
            go.transform.SetParent(transform, false);
            walker = go.AddComponent<HumanoidBody>();
            walker.wrapped = false;
            walker.skin = Kit.Solid(new Color(0.55f, 0.36f, 0.26f), 0.3f);
            walker.hair = Kit.Solid(new Color(0.045f, 0.025f, 0.02f), 0.4f);
            walker.shirt = Kit.Solid(queen ? new Color(0.45f, 0.06f, 0.3f) : new Color(0.06f, 0.2f, 0.45f), 0.3f);
            walker.veshti = Kit.Solid(new Color(0.05f, 0.05f, 0.08f), 0.2f);
            walker.border = Kit.Neon(colour, 1.6f);
            walker.footwear = Kit.Solid(new Color(0.2f, 0.11f, 0.06f), 0.25f);
            go.SetActive(true);
            walker.Assemble();
            VehicleFactory.Label(transform, peer.name, Vector3.up * 2.7f, 0.04f, colour, Quaternion.identity).gameObject.name = "Name";
            placed = false;
        }

        void Update()
        {
            Online room = Online.Room;
            Peer peer = room == null ? null : room.Partner;
            bool show = peer != null && Time.unscaledTime - room.PeerPoseAt < 6f;
            if (peer != null && builtFor != peer.look.id + peer.look.paint + peer.name + peer.second)
            {
                for (int i = transform.childCount - 1; i >= 0; i--) Destroy(transform.GetChild(i).gameObject);
                vehicle = null; walker = null;
                Build(peer);
            }
            if (vehicle == null) return;
            if (!show) { vehicle.gameObject.SetActive(false); walker.gameObject.SetActive(false); placed = false; return; }

            Core.Net.PlayerPose p = room.PeerPose;
            float age = Mathf.Min(0.35f, Time.unscaledTime - room.PeerPoseAt);
            Quaternion facing = Quaternion.Euler(0, p.Yaw, 0);
            Vector3 target = new Vector3(p.X, p.Y, p.Z) + facing * Vector3.forward * (p.Speed * age);
            Transform shown = p.InVehicle ? vehicle.transform : walker.transform;
            vehicle.gameObject.SetActive(p.InVehicle);
            walker.gameObject.SetActive(!p.InVehicle || vehicle.spec.IsBike);
            if (!placed || (target - last).sqrMagnitude > 900f) { last = target; shown.rotation = facing; placed = true; }
            float k = 1 - Mathf.Exp(-12 * Time.deltaTime);
            last = Vector3.Lerp(last, target, k);
            shown.position = last;
            shown.rotation = Quaternion.Slerp(shown.rotation, facing, k);
            Position = last;
            if (p.InVehicle)
            {
                vehicle.Animate(p.Speed, p.Steer, p.Brake, p.Nitro);
                if (vehicle.spec.IsBike) { walker.transform.position = vehicle.transform.TransformPoint(vehicle.seat); walker.transform.rotation = vehicle.transform.rotation; }
            }
            walker.riding = p.InVehicle;
            walker.speed = p.InVehicle ? 0 : Mathf.Abs(p.Speed);
            Transform label = transform.Find("Name");
            if (label != null && Camera.main != null)
            {
                label.position = last + Vector3.up * 2.7f;
                label.rotation = Quaternion.LookRotation(label.position - Camera.main.transform.position);
            }
        }
    }

    /// <summary>Shares the open world: sends this player's position and shows the partner's.</summary>
    public class OnlineWorld : MonoBehaviour
    {
        public RideInteraction ride;

        float next;
        Vector3 last;

        void Start() { new GameObject("Partner player").AddComponent<RemotePlayer>(); }

        void Update()
        {
            if (Online.Room == null || ride == null || ride.bike == null || Time.unscaledTime < next) return;
            float step = 0.1f;
            next = Time.unscaledTime + step;
            Transform t = ride.Riding ? ride.bike.transform : ride.rider.transform;
            float speed = ride.Riding ? ride.bike.Forward : Mathf.Min(6f, Vector3.Distance(t.position, last) / step);
            last = t.position;
            Online.Room.SendPose(new Core.Net.PlayerPose
            {
                X = t.position.x, Y = t.position.y, Z = t.position.z, Yaw = t.eulerAngles.y, Speed = speed,
                Steer = ride.bike.input.Steer, InVehicle = ride.Riding, Nitro = ride.Riding && ride.bike.Boosting,
                Brake = ride.Riding && ride.bike.input.Brake, Time = Time.time
            });
        }
    }
}
