// Pure C# (C# 5 syntax, no UnityEngine) so it can be tested without a Unity Editor.
using System;
using System.Collections.Generic;

namespace DuoVerse.Core.Racing
{
    public enum Part { Engine, Turbo, Nitro, Brakes, Tyres, Suspension, Steering, Aerodynamics, Armour }

    public enum Metric { RacesFinished, MetresDriven, Drifts, Wins, RewardsCollected, VehiclesUnlocked, Championships, VehiclesUpgraded }

    // Save data: public fields and arrays or lists only, so UnityEngine.JsonUtility can store it.
    [Serializable] public class Player { public string name; public int xp, level = 1; public string selected; }

    [Serializable] public class Owned { public string id; public int[] parts = new int[9]; public uint paint; public int rims, spoiler, kit; public uint neon; public bool favourite; }

    [Serializable] public class Quest { public string id; public int progress; public bool claimed; }

    [Serializable] public class RaceRecord { public string mode, vehicle, who; public int position, racers, coins, xp, day; public float seconds; }

    [Serializable] public class Settings { public float music = 0.7f, effects = 0.9f; public int quality = 1; public bool tilt; public int camera; }

    [Serializable] public class SaveData
    {
        public int version = 1;
        // The two people sharing this game. Field names are kept so older saves load.
        public Player king = new Player { name = "Player 1", selected = VehicleCatalog.Starter };
        public Player queen = new Player { name = "Player 2", selected = VehicleCatalog.Starter };
        public bool queenActive;
        public int coins = 500, diamonds = 5, tokens, trophies, energy = Career.MaxEnergy;
        public long energyStamp;
        public List<Owned> garage = new List<Owned>();
        public List<Quest> daily = new List<Quest>();
        public List<Quest> weekly = new List<Quest>();
        public int dailyDay = -1, weeklyWeek = -1;
        public List<RaceRecord> history = new List<RaceRecord>();
        public List<string> achievements = new List<string>();
        public int racesFinished, wins, drifts, championships;
        public float metresDriven;
        public Settings settings = new Settings();
    }

    public class QuestDef
    {
        public string Id, Title; public Metric Metric; public int Target, Coins, Xp, Tokens, Diamonds; public bool Weekly;
    }

    public class Achievement { public string Id, Title; public Func<SaveData, bool> Done; public int Coins, Diamonds; }

    /// <summary>All progression rules. The user interface only calls these, so locked
    /// vehicles, costs and rewards are checked in one place.</summary>
    public class Career
    {
        public const int MaxEnergy = 30, MaxPart = 5, EnergySeconds = 240, HistoryKept = 50;

        public readonly SaveData Data;

        public static readonly QuestDef[] Quests =
        {
            Q("d-races", "Complete 3 races", Metric.RacesFinished, 3, 600, 120, 0, 0, false),
            Q("d-distance", "Drive 5 km", Metric.MetresDriven, 5000, 400, 90, 0, 0, false),
            Q("d-drift", "Perform 10 drifts", Metric.Drifts, 10, 500, 100, 0, 0, false),
            Q("d-win", "Win a race", Metric.Wins, 1, 700, 150, 0, 1, false),
            Q("d-collect", "Collect 2 rewards", Metric.RewardsCollected, 2, 300, 60, 0, 0, false),
            Q("w-wins", "Win 10 races", Metric.Wins, 10, 4000, 700, 1, 3, true),
            Q("w-unlock", "Unlock a new vehicle", Metric.VehiclesUnlocked, 1, 2000, 400, 1, 0, true),
            Q("w-champ", "Complete a championship", Metric.Championships, 1, 5000, 900, 2, 5, true),
            Q("w-upgrade", "Upgrade 5 times", Metric.VehiclesUpgraded, 5, 2500, 450, 1, 0, true)
        };

        public static readonly Achievement[] Achievements =
        {
            A("first-finish", "First finish line", d => d.racesFinished >= 1, 300, 0),
            A("first-win", "First victory", d => d.wins >= 1, 500, 1),
            A("ten-wins", "Ten victories", d => d.wins >= 10, 3000, 5),
            A("drifter", "100 drifts", d => d.drifts >= 100, 2500, 3),
            A("traveller", "Drive 100 km", d => d.metresDriven >= 100000f, 5000, 5),
            A("collector", "Own 10 vehicles", d => d.garage.Count >= 10, 4000, 5),
            A("champion", "Win a championship", d => d.championships >= 1, 6000, 8),
            A("couple", "Both reach level 10", d => d.king.level >= 10 && d.queen.level >= 10, 5000, 10)
        };

        static QuestDef Q(string id, string title, Metric m, int target, int coins, int xp, int tokens, int diamonds, bool weekly)
        {
            return new QuestDef { Id = id, Title = title, Metric = m, Target = target, Coins = coins, Xp = xp, Tokens = tokens, Diamonds = diamonds, Weekly = weekly };
        }
        static Achievement A(string id, string title, Func<SaveData, bool> done, int coins, int diamonds)
        {
            return new Achievement { Id = id, Title = title, Done = done, Coins = coins, Diamonds = diamonds };
        }

        /// <summary>Wraps loaded data, repairing anything missing without discarding progress.</summary>
        public Career(SaveData data, DateTime now)
        {
            Data = data ?? new SaveData();
            if (Data.garage == null) Data.garage = new List<Owned>();
            if (Data.daily == null) Data.daily = new List<Quest>();
            if (Data.weekly == null) Data.weekly = new List<Quest>();
            if (Data.history == null) Data.history = new List<RaceRecord>();
            if (Data.achievements == null) Data.achievements = new List<string>();
            if (Data.settings == null) Data.settings = new Settings();
            if (Find(VehicleCatalog.Starter) == null) Data.garage.Add(NewOwned(VehicleCatalog.Find(VehicleCatalog.Starter)));
            foreach (Player p in new[] { Data.king, Data.queen })
            {
                if (p.level < 1) p.level = 1;
                if (CleanName(p.name) == null) p.name = p == Data.king ? "Player 1" : "Player 2";
                if (Find(p.selected) == null) p.selected = VehicleCatalog.Starter;
            }
            Refresh(now);
        }

        public Player Active { get { return Data.queenActive ? Data.queen : Data.king; } }

        public Player Partner { get { return Data.queenActive ? Data.king : Data.queen; } }

        public const int NameLength = 20;

        /// <summary>A name safe to show and send: trimmed, without markup or separators;
        /// null if nothing is left.</summary>
        public static string CleanName(string typed)
        {
            if (typed == null) return null;
            var s = new System.Text.StringBuilder();
            foreach (char c in typed) if (c >= ' ' && "<>|\"\\".IndexOf(c) < 0) s.Append(c);
            string r = s.ToString().Trim();
            if (r.Length > NameLength) r = r.Substring(0, NameLength).Trim();
            return r.Length == 0 ? null : r;
        }

        public static bool IsPlaceholderName(string name) { return name == "Player 1" || name == "Player 2"; }

        public bool Rename(Player p, string typed)
        {
            string name = CleanName(typed);
            if (p == null || name == null || name == p.name) return false;
            p.name = name;
            return true;
        }

        /// <summary>The garage is shared; unlocking uses the higher of the two levels.</summary>
        public int GarageLevel { get { return Math.Max(Data.king.level, Data.queen.level); } }

        public static int XpToNext(int level) { return 100 + (level - 1) * 60; }

        public Owned Find(string id)
        {
            foreach (Owned o in Data.garage) if (o.id == id) return o;
            return null;
        }

        static Owned NewOwned(VehicleSpec v) { return new Owned { id = v.Id, paint = v.Body.Paint }; }

        /// <summary>Null when the vehicle can be unlocked now, otherwise the reason.</summary>
        public string WhyLocked(VehicleSpec v)
        {
            if (v == null) return "Unknown vehicle";
            if (Find(v.Id) != null) return "Already owned";
            if (GarageLevel < v.UnlockLevel) return "Reach level " + v.UnlockLevel;
            if (Data.trophies < v.Trophies) return "Win " + v.Trophies + " trophies";
            if (Data.tokens < v.Tokens) return "Collect " + v.Tokens + " unlock tokens";
            if (Data.coins < v.Price) return "Earn " + v.Price + " coins";
            return null;
        }

        public bool Unlock(string id)
        {
            VehicleSpec v = VehicleCatalog.Find(id);
            if (WhyLocked(v) != null) return false;
            Data.coins -= v.Price;
            Data.tokens -= v.Tokens;
            Data.garage.Add(NewOwned(v));
            Count(Metric.VehiclesUnlocked, 1);
            CheckAchievements();
            return true;
        }

        public bool Select(string id)
        {
            if (Find(id) == null) return false;
            Active.selected = id;
            return true;
        }

        public static int UpgradeCost(VehicleSpec v, int currentLevel) { return (250 + v.Price / 12) * (currentLevel + 1); }

        public bool Upgrade(string id, Part part)
        {
            Owned o = Find(id);
            if (o == null || o.parts[(int)part] >= MaxPart) return false;
            int cost = UpgradeCost(VehicleCatalog.Find(id), o.parts[(int)part]);
            if (Data.coins < cost) return false;
            Data.coins -= cost;
            o.parts[(int)part]++;
            Count(Metric.VehiclesUpgraded, 1);
            return true;
        }

        public void AddXp(Player p, int amount)
        {
            p.xp += Math.Max(0, amount);
            while (p.xp >= XpToNext(p.level))
            {
                p.xp -= XpToNext(p.level);
                p.level++;
                Data.coins += 200 + p.level * 40;
                Data.diamonds += p.level % 5 == 0 ? 3 : 0;
                Data.energy = Math.Max(Data.energy, MaxEnergy);
            }
        }

        public bool SpendEnergy(int amount, DateTime now)
        {
            Regenerate(now);
            if (Data.energy < amount) return false;
            if (Data.energy >= MaxEnergy) Data.energyStamp = Seconds(now);
            Data.energy -= amount;
            return true;
        }

        public void Regenerate(DateTime now)
        {
            long t = Seconds(now);
            if (Data.energy >= MaxEnergy || Data.energyStamp <= 0 || t < Data.energyStamp) { Data.energyStamp = t; return; }
            long gained = (t - Data.energyStamp) / EnergySeconds;
            if (gained <= 0) return;
            Data.energy = (int)Math.Min(MaxEnergy, Data.energy + gained);
            Data.energyStamp += gained * EnergySeconds;
        }

        static long Seconds(DateTime t) { return t.Ticks / TimeSpan.TicksPerSecond; }
        static int Day(DateTime t) { return (int)(t.Ticks / TimeSpan.TicksPerDay); }

        /// <summary>Starts new daily and weekly quests when the date has moved on.</summary>
        public void Refresh(DateTime now)
        {
            // Day 0 of the tick count was a Monday, so weeks start on Mondays.
            int day = Day(now), week = day / 7;
            if (Data.dailyDay != day) { Data.dailyDay = day; Reset(Data.daily, false); }
            if (Data.weeklyWeek != week) { Data.weeklyWeek = week; Reset(Data.weekly, true); }
            Regenerate(now);
        }

        static void Reset(List<Quest> list, bool weekly)
        {
            list.Clear();
            foreach (QuestDef d in Quests) if (d.Weekly == weekly) list.Add(new Quest { id = d.Id });
        }

        public static QuestDef Definition(string id)
        {
            foreach (QuestDef d in Quests) if (d.Id == id) return d;
            return null;
        }

        public void Count(Metric metric, int amount)
        {
            if (amount <= 0) return;
            foreach (List<Quest> list in new[] { Data.daily, Data.weekly })
                foreach (Quest q in list)
                {
                    QuestDef d = Definition(q.id);
                    if (d != null && d.Metric == metric) q.progress = Math.Min(d.Target, q.progress + amount);
                }
        }

        public bool Claim(string questId)
        {
            foreach (List<Quest> list in new[] { Data.daily, Data.weekly })
                foreach (Quest q in list)
                {
                    QuestDef d = Definition(q.id);
                    if (q.id != questId || d == null || q.claimed || q.progress < d.Target) continue;
                    q.claimed = true;
                    Data.coins += d.Coins; Data.tokens += d.Tokens; Data.diamonds += d.Diamonds;
                    AddXp(Active, d.Xp);
                    Count(Metric.RewardsCollected, 1);
                    return true;
                }
            return false;
        }

        public void Drove(float metres, int drifts)
        {
            if (metres > 0)
            {
                int before = (int)Data.metresDriven;
                Data.metresDriven += metres;
                Count(Metric.MetresDriven, (int)Data.metresDriven - before);
            }
            if (drifts > 0) { Data.drifts += drifts; Count(Metric.Drifts, drifts); }
        }

        /// <summary>Records a race that was actually finished and pays its rewards.</summary>
        public RaceRecord Finish(RaceOutcome outcome, DateTime now)
        {
            Refresh(now);
            Reward r = Rules.RewardFor(outcome);
            RaceRecord record = new RaceRecord
            {
                mode = outcome.Mode.ToString(), vehicle = Active.selected, who = Data.queenActive ? "2" : "1", position = outcome.Position, racers = outcome.Racers,
                seconds = outcome.Seconds, coins = r.Coins, xp = r.Xp, day = Day(now)
            };
            Data.coins += r.Coins; Data.trophies += r.Trophies; Data.tokens += r.Tokens;
            AddXp(Active, r.Xp);
            Data.history.Insert(0, record);
            if (Data.history.Count > HistoryKept) Data.history.RemoveAt(Data.history.Count - 1);
            if (outcome.Completed)
            {
                Data.racesFinished++; Count(Metric.RacesFinished, 1);
                if (outcome.Won) { Data.wins++; Count(Metric.Wins, 1); }
                if (outcome.ChampionshipWon) { Data.championships++; Count(Metric.Championships, 1); }
            }
            CheckAchievements();
            return record;
        }

        public const int RefillPrice = 5, TokenPrice = 15, CoinPackPrice = 5, CoinPack = 1000;

        /// <summary>Exchanges use only diamonds earned in play; there is no real money.</summary>
        public bool BuyEnergy()
        {
            if (Data.diamonds < RefillPrice || Data.energy >= MaxEnergy) return false;
            Data.diamonds -= RefillPrice; Data.energy = MaxEnergy;
            return true;
        }

        public bool BuyToken()
        {
            if (Data.diamonds < TokenPrice) return false;
            Data.diamonds -= TokenPrice; Data.tokens++;
            return true;
        }

        public bool BuyCoins()
        {
            if (Data.diamonds < CoinPackPrice) return false;
            Data.diamonds -= CoinPackPrice; Data.coins += CoinPack;
            return true;
        }

        public void CheckAchievements()
        {
            foreach (Achievement a in Achievements)
            {
                if (Data.achievements.Contains(a.Id) || !a.Done(Data)) continue;
                Data.achievements.Add(a.Id);
                Data.coins += a.Coins; Data.diamonds += a.Diamonds;
            }
        }
    }
}
