// Pure C# (C# 5 syntax, no UnityEngine) so it can be tested without a Unity Editor.
using System;
using System.Collections.Generic;

namespace DuoVerse.Core.Racing
{
    public enum Mode { Street, Circuit, Drag, Drift, TimeTrial, Traffic, PoliceChase, OffRoad, Survival, Championship, Boss, FreeRoam }

    public class ModeRule
    {
        public Mode Mode; public string Title, Objective; public int Opponents, Laps, Energy, Coins, Xp; public float TimeLimit;
    }

    public class RaceOutcome
    {
        public Mode Mode; public int Position = 1, Racers = 1; public float Seconds, DriftScore, TargetScore;
        public bool Completed, ChampionshipWon, Survived;

        public bool Won
        {
            get
            {
                if (!Completed || Mode == Mode.FreeRoam) return false;
                switch (Mode)
                {
                    case Mode.Drift: return DriftScore >= TargetScore;
                    case Mode.TimeTrial: return Seconds <= TargetScore;
                    case Mode.PoliceChase: return Survived;
                    default: return Position == 1;
                }
            }
        }
    }

    public struct Reward { public int Coins, Xp, Trophies, Tokens; }

    /// <summary>Driving limits in real units, derived from a vehicle and its upgrades.</summary>
    public struct Performance
    {
        public float TopSpeed, Acceleration, Braking, TurnRate, Grip, NitroBoost, NitroSeconds, Durability;
    }

    public static class Rules
    {
        public static readonly ModeRule[] Modes =
        {
            M(Mode.Street, "Street Racing", "Finish first through the streets", 3, 1, 3, 700, 130, 0),
            M(Mode.Circuit, "Circuit Racing", "Finish first after three laps", 5, 3, 4, 1100, 200, 0),
            M(Mode.Drag, "Drag Racing", "Fastest down the straight", 1, 1, 2, 450, 80, 0),
            M(Mode.Drift, "Drift Challenge", "Reach the drift score in time", 0, 1, 3, 650, 130, 90),
            M(Mode.TimeTrial, "Time Trial", "Beat the target time", 0, 1, 2, 550, 110, 0),
            M(Mode.Traffic, "Traffic Racing", "Win through live traffic", 3, 1, 4, 950, 180, 0),
            M(Mode.PoliceChase, "Police Chase", "Stay free until the timer ends", 3, 1, 4, 1000, 190, 90),
            M(Mode.OffRoad, "Off-road Racing", "Win across rough ground", 3, 2, 4, 950, 180, 0),
            M(Mode.Survival, "Survival Racing", "Last place is eliminated each lap", 5, 5, 5, 1500, 280, 0),
            M(Mode.Championship, "Championship", "Most points over three rounds", 5, 2, 8, 3200, 550, 0),
            M(Mode.Boss, "Boss Battle", "Beat the champion one to one", 1, 2, 5, 1800, 320, 0),
            M(Mode.FreeRoam, "Free Roam", "Explore", 0, 0, 0, 0, 0, 0)
        };

        static ModeRule M(Mode m, string title, string objective, int opponents, int laps, int energy, int coins, int xp, float limit)
        {
            return new ModeRule { Mode = m, Title = title, Objective = objective, Opponents = opponents, Laps = laps, Energy = energy, Coins = coins, Xp = xp, TimeLimit = limit };
        }

        public static ModeRule For(Mode mode)
        {
            foreach (ModeRule r in Modes) if (r.Mode == mode) return r;
            throw new ArgumentException("Unknown mode");
        }

        public static Reward RewardFor(RaceOutcome o)
        {
            Reward r = new Reward();
            if (!o.Completed || o.Mode == Mode.FreeRoam) return r;
            ModeRule rule = For(o.Mode);
            float share = o.Won ? 1f : o.Position == 2 ? 0.55f : o.Position == 3 ? 0.35f : 0.2f;
            r.Coins = (int)(rule.Coins * share);
            r.Xp = (int)(rule.Xp * Math.Max(share, 0.3f));
            r.Trophies = o.Won ? (o.Mode == Mode.Championship ? 12 : o.Mode == Mode.Boss ? 8 : 3) : 0;
            r.Tokens = o.Won && (o.Mode == Mode.Boss || o.ChampionshipWon) ? 1 : 0;
            return r;
        }

        /// <summary>Every part raises at least one driving limit at every level.</summary>
        public static Performance Perform(VehicleSpec v, Owned o)
        {
            int[] p = o != null ? o.parts : new int[9];
            Func<Part, float> lv = part => p[(int)part];
            float speed = v.Speed * (1 + 0.025f * lv(Part.Engine) + 0.015f * lv(Part.Aerodynamics) + 0.01f * lv(Part.Turbo));
            float accel = v.Acceleration * (1 + 0.025f * lv(Part.Engine) + 0.035f * lv(Part.Turbo));
            float brake = v.Braking * (1 + 0.07f * lv(Part.Brakes) + 0.015f * lv(Part.Tyres));
            float turn = v.Handling * (1 + 0.04f * lv(Part.Steering) + 0.02f * lv(Part.Suspension));
            float grip = v.Handling * (1 + 0.045f * lv(Part.Tyres) + 0.025f * lv(Part.Suspension) + 0.015f * lv(Part.Aerodynamics));
            return new Performance
            {
                TopSpeed = 20f + speed * 0.78f,
                Acceleration = 3.5f + accel * 0.13f,
                Braking = 8f + brake * 0.2f,
                TurnRate = 55f + turn * 0.6f,
                Grip = 4f + grip * 0.12f,
                NitroBoost = 1.18f + v.Nitro * 0.0022f + 0.025f * lv(Part.Nitro),
                NitroSeconds = 2f + v.Nitro * 0.025f + 0.35f * lv(Part.Nitro),
                Durability = 100f * (1 + 0.2f * lv(Part.Armour))
            };
        }
    }

    public class Racer
    {
        public string Name; public int Next, Lap; public float ToNext, FinishTime; public bool Finished, Eliminated;
    }

    /// <summary>Checkpoint order, laps, positions and the finish. Points are x,z pairs.</summary>
    public class RaceTracker
    {
        public readonly float[] Points;
        public readonly int Laps;
        public readonly bool Loop, Survival;
        public readonly List<Racer> Racers = new List<Racer>();
        public float Radius = 9f;

        public RaceTracker(float[] points, int laps, bool loop, bool survival)
        {
            if (points == null || points.Length < 4) throw new ArgumentException("A track needs two or more checkpoints");
            Points = points; Laps = loop ? Math.Max(1, laps) : 1; Loop = loop; Survival = survival;
        }

        public int Count { get { return Points.Length / 2; } }

        public Racer Add(string name)
        {
            Racer r = new Racer { Name = name };
            Racers.Add(r);
            return r;
        }

        public void Move(Racer r, float x, float z, float time)
        {
            if (r.Finished || r.Eliminated) return;
            float dx = Points[r.Next * 2] - x, dz = Points[r.Next * 2 + 1] - z;
            r.ToNext = (float)Math.Sqrt(dx * dx + dz * dz);
            if (r.ToNext > Radius) return;
            r.Next++;
            if (r.Next < Count) return;
            r.Next = 0;
            r.Lap++;
            if (r.Lap >= Laps) { r.Finished = true; r.FinishTime = time; return; }
            if (Survival) EliminateLast(r.Lap);
        }

        /// <summary>When all but one of those remaining have completed a lap, the other is out.</summary>
        void EliminateLast(int lap)
        {
            Racer behind = null;
            int waiting = 0, remaining = 0;
            foreach (Racer r in Racers)
            {
                if (r.Eliminated) continue;
                remaining++;
                if (r.Lap < lap) { waiting++; behind = r; }
            }
            if (waiting == 1 && remaining > 1) behind.Eliminated = true;
        }

        static int Compare(Racer a, Racer b)
        {
            if (a.Finished != b.Finished) return a.Finished ? -1 : 1;
            if (a.Finished) return a.FinishTime.CompareTo(b.FinishTime);
            if (a.Eliminated != b.Eliminated) return a.Eliminated ? 1 : -1;
            if (a.Lap != b.Lap) return b.Lap - a.Lap;
            if (a.Next != b.Next) return b.Next - a.Next;
            return a.ToNext.CompareTo(b.ToNext);
        }

        public int Position(Racer r)
        {
            int p = 1;
            foreach (Racer other in Racers) if (other != r && Compare(other, r) < 0) p++;
            return p;
        }
    }

    /// <summary>Counts a drift when the vehicle slides sideways at speed for long enough.</summary>
    public class DriftMeter
    {
        public int Drifts; public float Score;
        float held; bool counted;

        public void Step(float forwardSpeed, float sideSpeed, float dt)
        {
            bool sliding = Math.Abs(forwardSpeed) > 8f && Math.Abs(sideSpeed) > 3f;
            if (!sliding) { held = 0; counted = false; return; }
            held += dt;
            Score += Math.Abs(sideSpeed) * Math.Abs(forwardSpeed) * dt * 0.25f;
            if (!counted && held >= 0.6f) { Drifts++; counted = true; }
        }
    }
}
