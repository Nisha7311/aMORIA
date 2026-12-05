using System;
using System.Collections.Generic;
using DuoVerse.Core.Racing;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>A computer driver: follows the track, brakes for bends, or hunts a target.</summary>
    public class AiDriver : MonoBehaviour
    {
        public CarController car;
        public Track track;
        public Transform hunt;
        public float skill = 0.9f, lane;
        public bool traffic;

        int index;
        float stuck;

        public void Place(int at) { index = at; }

        void FixedUpdate()
        {
            index = track.Nearest(transform.position, index);
            float speed = Mathf.Abs(car.Forward);
            int ahead = index + 2 + Mathf.RoundToInt(speed * 0.09f);
            Vector3 right = Vector3.Cross(Vector3.up, track.Direction(ahead));
            Vector3 target = track.Point(ahead) + right * lane;
            if (hunt != null && (hunt.position - transform.position).magnitude < 28f) target = hunt.position;
            Vector3 local = transform.InverseTransformPoint(target);
            float angle = Mathf.Atan2(local.x, local.z) * Mathf.Rad2Deg;
            float bend = Vector3.Angle(track.Direction(index), track.Direction(index + 3 + Mathf.RoundToInt(speed * 0.2f)));
            float safe = car.perf.TopSpeed * skill * Mathf.Lerp(1f, 0.42f, Mathf.Clamp01(bend / 75f));
            if (traffic) safe = 11f;
            car.input = new DriveInput
            {
                Steer = Mathf.Clamp(angle / 22f, -1f, 1f),
                Throttle = speed < safe ? 1f : 0f,
                Brake = speed > safe + 6f,
                Nitro = !traffic && bend < 6f && skill > 0.9f && car.NitroLeft > 0.6f
            };
            if (car.locked) return;
            stuck = speed < 1.5f ? stuck + Time.fixedDeltaTime : 0;
            if (stuck > 2.5f) { stuck = 0; car.Recover(track.Point(index) + Vector3.up * 0.4f, Quaternion.LookRotation(track.Direction(index))); }
        }
    }

    /// <summary>Runs one race from the countdown to the results.</summary>
    public partial class RaceDirector : MonoBehaviour
    {
        public Camera cam;
        public Light sun;
        public DayNightCycle sky;

        ModeRule rule;
        RaceRequest request;
        Track track;
        RaceTracker tracker;
        CarController player, partner;
        ChaseCamera chase;
        readonly List<CarController> cars = new List<CarController>();
        readonly List<Racer> racers = new List<Racer>();
        float clock, countdown = 4f, target, caught, sync, wrong;
        bool over;
        int playerIndex;
        RaceRecord record;
        RaceOutcome outcome;

        static readonly string[] Names = { "Vikram", "Meera", "Arjun", "Divya", "Karthik", "Priya" };

        void Start()
        {
            Time.timeScale = 1f;
            GameState.Apply();
            AudioListener.volume = GameState.Effects;
            Assemble(GameState.Request);
        }

        public void Assemble(RaceRequest r)
        {
            request = r;
            rule = Rules.For(r.Mode);
            if (sky != null)
            {
                sky.realSecondsPerGameHour = 0;
                sky.hour = r.Mode == Mode.OffRoad ? 15.5f : r.Mode == Mode.Circuit || r.Mode == Mode.Championship ? 17.7f : r.Mode == Mode.Drift ? 18.1f : r.Mode == Mode.Drag ? 6.7f : 19.4f;
                sky.Apply();
            }
            track = new GameObject("Track").AddComponent<Track>();
            track.Build(r.Mode, r.Round);

            Career career = GameState.Career;
            VehicleSpec mine = VehicleCatalog.Find(career.Active.selected);
            int opponents = r.Online ? 0 : r.Mode == Mode.Traffic ? 3 : rule.Opponents;
            int first = track.loop ? 0 : 6;
            var grid = new List<Vector3>();
            for (int i = 0; i <= opponents + 1; i++) grid.Add(Slot(first, i));

            playerIndex = first;
            player = Spawn(mine, career.Find(mine.Id), grid[r.Online && Online.Room != null && !Online.Room.Host ? 1 : 0], first);
            player.GetComponent<EngineAudio>().player = true;

            List<VehicleSpec> field = Field(mine, r.Mode == Mode.Boss);
            var random = new System.Random(r.Round * 17 + (int)r.Mode + career.Data.racesFinished);
            float level = Mathf.Min(0.1f, career.GarageLevel * 0.004f);
            for (int i = 0; i < opponents; i++)
            {
                VehicleSpec v = field[random.Next(field.Count)];
                CarController c = Spawn(v, null, grid[i + 1], first);
                var ai = c.gameObject.AddComponent<AiDriver>();
                ai.car = c; ai.track = track; ai.Place(first);
                ai.skill = 0.76f + level + (float)random.NextDouble() * 0.1f + (r.Mode == Mode.Boss ? 0.1f : 0);
                ai.lane = ((i % 3) - 1) * track.width * 0.2f;
                if (r.Mode == Mode.PoliceChase) Police(c, ai, i);
            }
            if (r.Couple)
            {
                Player other = career.Data.queenActive ? career.Data.king : career.Data.queen;
                VehicleSpec v = VehicleCatalog.Find(other.selected);
                Owned look = career.Find(v.Id);
                partner = Spawn(v, new Owned { id = v.Id, paint = career.Data.queenActive ? 0x1456C8u : 0xFF3FA4u, neon = career.Data.queenActive ? 0x20C8FFu : 0xFF30B0u, parts = look.parts }, grid[opponents + 1], first);
                var ai = partner.gameObject.AddComponent<AiDriver>();
                ai.car = partner; ai.track = track; ai.Place(first); ai.skill = 0.88f; ai.lane = track.width * 0.25f;
            }
            if (r.Mode == Mode.Traffic && !r.Online) Traffic(random);

            int laps = r.Mode == Mode.Drift || r.Mode == Mode.PoliceChase || r.Mode == Mode.FreeRoam ? 99 : Mathf.Max(1, rule.Laps);
            tracker = new RaceTracker(track.Checkpoints(first), laps, track.loop, r.Mode == Mode.Survival);
            tracker.Radius = track.width * 0.85f;
            racers.Add(tracker.Add(career.Active.title + " " + career.Active.name));
            for (int i = 1; i < cars.Count; i++)
                racers.Add(tracker.Add(cars[i] == partner ? "Partner" : r.Mode == Mode.Boss ? "Champion" : Names[(i - 1) % Names.Length]));

            if (r.Online) JoinRemote();

            float par = (track.Length - 20f) / (player.perf.TopSpeed * 0.62f) + 3f;
            target = r.Mode == Mode.TimeTrial ? par : r.Mode == Mode.Drift ? 1800f + career.GarageLevel * 40f : rule.TimeLimit;

            chase = cam.gameObject.AddComponent<ChaseCamera>();
            chase.car = player;
            chase.mode = career.Data.settings.camera;
            cam.transform.position = player.transform.position - player.transform.forward * 9f + Vector3.up * 4f;
            cam.transform.LookAt(player.transform);
            BuildHud();
            if (!Application.isPlaying) Hud();
        }

        Vector3 Slot(int first, int i)
        {
            Vector3 f = track.Direction(first), right = Vector3.Cross(Vector3.up, f);
            return track.Point(first) - f * (3f + (i / 2) * 8f) + right * ((i % 2 == 0 ? -1 : 1) * track.width * 0.22f) + Vector3.up * 0.2f;
        }

        CarController Spawn(VehicleSpec v, Owned owned, Vector3 at, int first)
        {
            CarController c = CarController.Create(v, owned, at, Quaternion.LookRotation(track.Direction(first)));
            c.locked = true;
            cars.Add(c);
            return c;
        }

        /// <summary>Opponents close to the player's vehicle in overall performance.</summary>
        static List<VehicleSpec> Field(VehicleSpec mine, bool boss)
        {
            int power = mine.Speed + mine.Acceleration + mine.Handling + (boss ? 18 : 0);
            var list = new List<VehicleSpec>(VehicleCatalog.All);
            list.Sort((a, b) => Math.Abs(a.Speed + a.Acceleration + a.Handling - power) - Math.Abs(b.Speed + b.Acceleration + b.Handling - power));
            list.RemoveRange(10, list.Count - 10);
            return list;
        }

        void Police(CarController c, AiDriver ai, int i)
        {
            ai.hunt = player.transform; ai.skill = 0.9f + i * 0.04f; ai.lane = 0;
            c.perf.TopSpeed = player.perf.TopSpeed * (0.9f + i * 0.035f);
            c.perf.Acceleration = player.perf.Acceleration * 0.92f;
            BodyShape s = c.rig.spec.Body;
            float roof = s.Bike ? 1.3f : s.Ride + s.Height + s.CabinHeight + 0.1f;
            ProcMesh.Part("Red", c.transform, ProcMesh.Box(new Vector3(0.35f, 0.14f, 0.2f)), Kit.Neon(Color.red, 8f), new Vector3(-0.2f, roof, -0.2f));
            ProcMesh.Part("Blue", c.transform, ProcMesh.Box(new Vector3(0.35f, 0.14f, 0.2f)), Kit.Neon(new Color(0.1f, 0.3f, 1f), 8f), new Vector3(0.2f, roof, -0.2f));
            // Pursuers start behind the player.
            Vector3 back = player.transform.position - player.transform.forward * (16f + i * 7f) + player.transform.right * (i - 1) * 4f;
            c.Recover(back, player.transform.rotation);
        }

        void Traffic(System.Random random)
        {
            string[] kinds = { "hatch-kuruvi", "sedan-delta-lx", "suv-yercaud", "jeep-vetta", "sedan-madurai-classic" };
            for (int i = 0; i < 11; i++)
            {
                int at = 12 + i * (track.path.Count - 24) / 11;
                VehicleSpec v = VehicleCatalog.Find(kinds[i % kinds.Length]) ?? VehicleCatalog.All[0];
                float lane = (random.Next(3) - 1) * track.width * 0.27f;
                Vector3 right = Vector3.Cross(Vector3.up, track.Direction(at));
                CarController c = CarController.Create(v, null, track.Point(at) + right * lane + Vector3.up * 0.2f, Quaternion.LookRotation(track.Direction(at)));
                var ai = c.gameObject.AddComponent<AiDriver>();
                ai.car = c; ai.track = track; ai.Place(at); ai.traffic = true; ai.lane = lane;
            }
        }

        void Update()
        {
            if (player == null) return;
            ReadInput();
            if (request.Online && !Handshake()) { Hud(); return; }
            if (countdown > 0)
            {
                countdown -= Time.deltaTime;
                if (countdown <= 1f) foreach (CarController c in cars) c.locked = false;
                if (countdown <= 0) countdown = 0;
            }
            Hud();
        }

        void FixedUpdate()
        {
            if (player == null || over || countdown > 1f) return;
            float dt = Time.fixedDeltaTime;
            clock += dt;
            for (int i = 0; i < cars.Count; i++)
            {
                Vector3 p = cars[i].transform.position;
                bool wasDone = racers[i].Finished;
                tracker.Move(racers[i], p.x, p.z, clock);
                if (!wasDone && racers[i].Finished && i > 0) cars[i].speedScale = 0.35f;
                if (racers[i].Eliminated) cars[i].locked = true;
            }

            // Recover a player who has left the road far behind or is pointing the wrong way for long.
            playerIndex = track.Nearest(player.transform.position, playerIndex);
            wrong = (track.Point(playerIndex) - player.transform.position).magnitude > track.width * 1.6f ? wrong + dt : 0;
            if (wrong > 2f) ResetPlayer();

            if (partner != null)
            {
                bool close = (partner.transform.position - player.transform.position).magnitude < 18f;
                if (player.boostLeft <= 0) sync = Mathf.Clamp01(sync + (close ? dt / 9f : -dt / 30f));
                // The partner waits when left behind, so the pair can stay together.
                partner.speedScale = Vector3.Dot(partner.transform.position - player.transform.position, player.transform.forward) < -12f ? 1.18f : close ? 1f : 0.82f;
            }

            if (request.Online) TrackRemote();

            Racer me = racers[0];
            switch (request.Mode)
            {
                case Mode.Drift:
                    if (clock >= rule.TimeLimit || player.drift.Score >= target) End(true);
                    break;
                case Mode.PoliceChase:
                    bool held = false;
                    for (int i = 1; i < cars.Count; i++) held |= cars[i] != partner && (cars[i].transform.position - player.transform.position).magnitude < 6.5f;
                    caught = Mathf.Clamp(caught + (held && Mathf.Abs(player.Forward) < 14f ? dt : -dt * 0.4f), 0, 3f);
                    if (caught >= 3f) End(false);
                    else if (clock >= target) End(true);
                    break;
                case Mode.Survival:
                    int left = 0;
                    foreach (Racer r in racers) if (!r.Eliminated) left++;
                    if (me.Eliminated || me.Finished || left == 1) End(!me.Eliminated);
                    break;
                default:
                    if (me.Finished) End(true);
                    break;
            }
        }

        void ResetPlayer()
        {
            wrong = 0;
            player.Recover(track.Point(playerIndex) + Vector3.up * 0.4f, Quaternion.LookRotation(track.Direction(playerIndex)));
        }

        void End(bool completed)
        {
            if (over) return;
            over = true;
            bool survived = request.Mode == Mode.PoliceChase && completed;
            int position = tracker.Position(racers[0]);
            outcome = new RaceOutcome
            {
                Mode = request.Mode, Position = request.Mode == Mode.PoliceChase || request.Mode == Mode.Drift || request.Mode == Mode.TimeTrial ? 1 : position,
                Racers = Mathf.Max(1, racers.Count), Seconds = clock, Completed = completed, Survived = survived,
                DriftScore = player.drift.Score, TargetScore = target
            };
            if ((request.Mode == Mode.Drift || request.Mode == Mode.TimeTrial) && !outcome.Won) outcome.Position = 2;
            if (request.Mode == Mode.Championship && completed)
            {
                int[] award = { 10, 6, 4, 3, 2, 1, 0, 0 };
                for (int i = 0; i < racers.Count && i < request.Points.Length; i++) request.Points[i] += award[Mathf.Min(7, tracker.Position(racers[i]) - 1)];
                if (request.Round < 2) { Finished(false); return; }
                int better = 0;
                for (int i = 1; i < racers.Count; i++) if (request.Points[i] > request.Points[0]) better++;
                outcome.Position = better + 1;
                outcome.ChampionshipWon = better == 0;
            }
            Finished(true);
        }

        /// <summary>Pays and records the race; an unfinished championship round only moves on.</summary>
        void Finished(bool pay)
        {
            player.locked = true;
            Career career = GameState.Career;
            career.Drove(player.Metres, player.drift.Drifts);
            if (pay)
            {
                record = career.Finish(outcome, DateTime.Now);
                if (request.Couple && partner != null && outcome.Completed && tracker.Position(racers[0]) <= 3 && tracker.Position(racers[cars.IndexOf(partner)]) <= 3)
                {
                    career.Data.coins += 500; career.AddXp(career.Data.king, 60); career.AddXp(career.Data.queen, 60);
                    record.coins += 500;
                }
            }
            GameState.Save();
            if (request.Online && Online.Room != null && outcome.Completed) Online.Room.Finished(clock);
            Results(pay);
        }

        public void Quit()
        {
            if (!over) { GameState.Career.Drove(player.Metres, player.drift.Drifts); }
            GameState.HubScreen = request.Online ? "Multiplayer" : "Home";
            GameState.Go(GameState.HubScene);
        }
    }
}
