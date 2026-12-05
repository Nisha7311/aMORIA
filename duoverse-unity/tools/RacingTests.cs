// Tests for the racing rules, runnable without Unity.
using System;
using System.Collections.Generic;
using System.Web.Script.Serialization;
using DuoVerse.Core.Racing;

public static class RacingTests
{
    static int passed;
    static List<string> failed;
    static void Check(bool ok, string what) { if (ok) passed++; else failed.Add(what); }

    public static string Run()
    {
        passed = 0; failed = new List<string>();
        DateTime now = new DateTime(2026, 12, 7, 10, 0, 0);

        var all = VehicleCatalog.All;
        Check(all.Count >= 100, "at least 100 vehicles: " + all.Count);
        var ids = new HashSet<string>(); var shapes = new HashSet<string>(); var voices = new HashSet<string>(); var cats = new HashSet<Category>();
        bool valid = true;
        foreach (VehicleSpec v in all)
        {
            ids.Add(v.Id); cats.Add(v.Category);
            shapes.Add(v.Body.Length + "/" + v.Body.Width + "/" + v.Body.Height + "/" + v.Body.Nose + "/" + v.Body.Paint);
            voices.Add(v.Engine.IdleHz + "/" + v.Engine.Rasp + "/" + v.Engine.Whine);
            valid &= v.Speed > 0 && v.Speed < 100 && v.UnlockLevel >= 1 && v.Price >= 0 && v.Body.Length > 1;
        }
        Check(ids.Count == all.Count, "ids unique");
        Check(shapes.Count == all.Count, "every body differs: " + shapes.Count);
        Check(voices.Count == all.Count, "every engine note differs: " + voices.Count);
        Check(cats.Count == 20, "20 categories");
        Check(valid, "stats in range");

        Career c = new Career(null, now);
        Check(c.Data.garage.Count == 1 && c.Data.garage[0].id == VehicleCatalog.Starter, "starts with one bike");
        VehicleSpec hatch = VehicleCatalog.Find("hatch-kuruvi");
        Check(hatch.UnlockLevel == 3 && c.WhyLocked(hatch) == "Reach level 3", "hatchback locked by level");
        Check(!c.Unlock(hatch.Id) && !c.Select(hatch.Id), "locked vehicle cannot be taken");
        c.Data.coins = 0; c.AddXp(c.Data.king, 100 + 160);
        Check(c.Data.king.level == 3, "levels gained: " + c.Data.king.level);
        c.Data.coins = hatch.Price - 1;
        Check(c.WhyLocked(hatch) == "Earn " + hatch.Price + " coins", "locked by price");
        c.Data.coins = hatch.Price + 5000;
        Check(c.Unlock(hatch.Id) && c.Select(hatch.Id) && c.Data.coins == 5000, "unlock charges and selects");
        Check(!c.Unlock(hatch.Id), "cannot buy twice");

        Performance before = Rules.Perform(hatch, c.Find(hatch.Id));
        bool everyPartHelps = true;
        foreach (Part part in Enum.GetValues(typeof(Part)))
        {
            Owned o = new Owned { id = hatch.Id };
            o.parts[(int)part] = 1;
            Performance a = Rules.Perform(hatch, o), z = Rules.Perform(hatch, new Owned());
            everyPartHelps &= a.TopSpeed > z.TopSpeed || a.Acceleration > z.Acceleration || a.Braking > z.Braking || a.TurnRate > z.TurnRate || a.Grip > z.Grip || a.NitroBoost > z.NitroBoost || a.Durability > z.Durability;
        }
        Check(everyPartHelps, "every upgrade improves something");
        int coins = c.Data.coins;
        Check(c.Upgrade(hatch.Id, Part.Engine) && c.Data.coins < coins, "upgrade charges");
        Check(Rules.Perform(hatch, c.Find(hatch.Id)).TopSpeed > before.TopSpeed, "engine raises top speed");
        c.Data.coins = 1000000;
        for (int i = 0; i < 10; i++) c.Upgrade(hatch.Id, Part.Engine);
        Check(c.Find(hatch.Id).parts[0] == Career.MaxPart, "upgrade level capped");

        coins = c.Data.coins;
        c.Finish(new RaceOutcome { Mode = Mode.Circuit, Position = 1, Racers = 6, Completed = true }, now);
        Check(c.Data.coins >= coins + 1100 && c.Data.wins == 1 && c.Data.history.Count == 1 && c.Data.trophies == 3, "win pays");
        int wins = c.Data.wins, trophies = c.Data.trophies;
        c.Finish(new RaceOutcome { Mode = Mode.Circuit, Position = 1, Completed = false }, now);
        Check(c.Data.wins == wins && c.Data.trophies == trophies && c.Data.history[0].coins == 0, "abandoned race pays nothing");
        Check(c.Claim("d-win") && !c.Claim("d-win"), "quest claimed once");
        Check(!c.Claim("d-races"), "unfinished quest not claimable");
        c.Drove(5200, 11);
        Check(c.Claim("d-distance") && c.Claim("d-drift"), "distance and drift quests");
        c.Refresh(now.AddDays(1));
        Check(!c.Claim("d-win") && c.Data.daily.Count == 5 && c.Data.weekly[0].progress == 1, "daily reset keeps weekly");

        c.Data.energy = Career.MaxEnergy;
        Check(c.SpendEnergy(30, now) && !c.SpendEnergy(1, now), "energy limit");
        c.Regenerate(now.AddSeconds(Career.EnergySeconds * 3 + 5));
        Check(c.Data.energy == 3, "energy returns: " + c.Data.energy);

        var js = new JavaScriptSerializer();
        c.Data.settings.quality = 2;
        string saved = js.Serialize(c.Data);
        Career again = new Career(js.Deserialize<SaveData>(saved), now.AddDays(1));
        Check(again.Data.garage.Count == c.Data.garage.Count && again.Find(hatch.Id).parts[0] == 5 && again.Data.king.level == c.Data.king.level
            && again.Data.coins == c.Data.coins && again.Data.settings.quality == 2 && again.Data.history.Count == c.Data.history.Count, "save and load keeps progress");

        Check(again.Rename(again.Active, "  Meena <b>|  ") && again.Active.name == "Meena b", "name cleaned: " + again.Active.name);
        Check(!again.Rename(again.Active, "   ") && Career.CleanName("<>") == null, "empty name refused");
        Check(Career.CleanName("abcdefghijklmnopqrstuvwxyz").Length == 20 && again.Partner == again.Data.queen, "name length and partner");
        var old = js.Deserialize<SaveData>("{\"version\":1,\"coins\":77,\"king\":{\"title\":\"King\",\"name\":\"Nisha\",\"level\":4,\"selected\":\"bike-nila-100\"},\"garage\":[]}");
        Check(new Career(old, now).Data.king.level == 4 && old.coins == 77 && old.king.name == "Nisha", "older save still loads");

        var t = new RaceTracker(new float[] { 0, 100, 100, 100, 100, 0, 0, 0 }, 2, true, false);
        Racer me = t.Add("me"), ai = t.Add("ai");
        t.Move(me, 0, 99, 1); t.Move(ai, 0, 50, 1);
        Check(t.Position(me) == 1 && t.Position(ai) == 2, "leader first");
        t.Move(ai, 100, 0, 2);
        Check(ai.Next == 0, "checkpoints cannot be skipped");
        float[,] lap = { { 100, 100 }, { 100, 0 }, { 0, 0 }, { 0, 100 }, { 100, 100 }, { 100, 0 }, { 0, 0 } };
        for (int i = 0; i < 7; i++) t.Move(me, lap[i, 0], lap[i, 1], 3 + i);
        Check(me.Finished && me.Lap == 2 && t.Position(me) == 1, "finish after two laps");

        var s = new RaceTracker(new float[] { 0, 100, 0, 0 }, 3, true, true);
        Racer a1 = s.Add("a"), b1 = s.Add("b"), c1 = s.Add("c");
        foreach (Racer r in new[] { a1, b1 }) { s.Move(r, 0, 100, 1); s.Move(r, 0, 0, 2); }
        Check(c1.Eliminated && !a1.Eliminated && !b1.Eliminated, "survival eliminates last");

        var d = new DriftMeter();
        for (int i = 0; i < 60; i++) d.Step(20, 6, 0.02f);
        d.Step(20, 0, 0.02f);
        for (int i = 0; i < 10; i++) d.Step(20, 6, 0.02f);
        Check(d.Drifts == 1 && d.Score > 0, "drift counted once");

        Check(new RaceOutcome { Mode = Mode.TimeTrial, Completed = true, Seconds = 50, TargetScore = 60 }.Won, "time trial win");
        Check(Rules.Modes.Length == 12, "twelve modes");

        return "vehicles: " + all.Count + "\npassed: " + passed + "  failed: " + failed.Count + "\n" + string.Join("\n", failed.ToArray());
    }
}
