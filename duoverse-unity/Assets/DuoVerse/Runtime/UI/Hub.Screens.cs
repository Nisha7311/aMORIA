using System;
using System.Collections.Generic;
using DuoVerse.Core.Racing;
using UnityEngine;
using UnityEngine.UI;

namespace DuoVerse
{
    public partial class Hub
    {
        string inspect, compare;
        Category category = Category.NormalBike;
        int page = -1, tab;

        RectTransform Window(string title, float x = 262, float w = 1713)
        {
            RectTransform r = Ui.Rect(screen, title, x, 132, w, 970, 0.5f, 0.5f);
            Ui.Panel(r, Ui.Purple, new Color(0.03f, 0.045f, 0.13f, 0.86f), 18, 14);
            Ui.Glow(Ui.Label(r, title.ToUpperInvariant(), 36, 14, w - 60, 62, 50, Color.white), Ui.Pink, 3);
            return r;
        }

        static Text Line(Transform p, string text, float x, float y, float w, float size = 27, Color? colour = null)
        {
            return Ui.Label(p, text, x, y, w, size * 1.4f, size, colour ?? Color.white);
        }

        // ---------------------------------------------------------------- garage

        static readonly uint[] Paints = { 0xC8101Eu, 0xF25C05u, 0xF2B705u, 0x0F8A5Fu, 0x00A8B5u, 0x1456C8u, 0x1E6BFFu, 0x6B2FBFu, 0xFF3FA4u, 0xE8E8EEu, 0x8E959Eu, 0x141418u };
        static readonly uint[] Neons = { 0u, 0x20C8FFu, 0xFF30B0u, 0x9050FFu, 0x30FF90u, 0xFFB020u };

        static string Spaced(string name)
        {
            var s = new System.Text.StringBuilder();
            foreach (char c in name) { if (s.Length > 0 && char.IsUpper(c)) s.Append(' '); s.Append(c); }
            return s.ToString();
        }

        void Garage()
        {
            VehicleSpec v = VehicleCatalog.Find(inspect) ?? VehicleCatalog.Find(C.Active.selected);
            inspect = v.Id;
            Owned owned = C.Find(v.Id);

            var drag = Ui.Rect(screen, "Turntable", 250, 130, 1010, 670, 0.5f, 0.5f);
            Ui.Solid(drag, new Color(0, 0, 0, 0), true);
            var area = drag.gameObject.AddComponent<DragArea>();
            area.dragged = showroom.Turn;
            area.zoomed = showroom.Zoom;
            Ui.Glow(Ui.Label(drag, v.Name, 24, 4, 900, 74, 62, Color.white), Ui.Cyan, 3);
            Ui.Label(drag, Spaced(v.Category.ToString()) + "   •   " + v.Rarity + (owned != null ? "   •   Owned" : ""), 26, 76, 900, 36, 28, Ui.Gold);
            Ui.Label(drag, "Drag to rotate 360°.  Pinch or scroll to zoom.", 26, 620, 700, 34, 23, Ui.Faint);

            RectTransform side = Ui.Rect(screen, "Details", 1275, 132, 700, 735, 1, 0.5f);
            Ui.Panel(side, Ui.Cyan, new Color(0.03f, 0.045f, 0.13f, 0.9f), 18, 12);
            string[] tabs = { "STATS", "UPGRADE", "STYLE" };
            for (int i = 0; i < 3; i++)
            {
                int index = i;
                Ui.Button(side, tabs[i], 24 + i * 222, 18, 208, 56, tab == i ? Ui.Pink : Ui.Purple, () => { tab = index; Open("Garage"); }, 28);
            }
            if (tab == 1 && owned != null) Upgrades(side, v, owned);
            else if (tab == 2 && owned != null) Styles(side, v, owned);
            else if (tab != 0) Line(side, "Unlock this vehicle to upgrade and style it.", 40, 130, 620, 29, Ui.Faint);
            else Stats(side, v, owned);

            if (owned == null)
            {
                string why = C.WhyLocked(v);
                Line(side, "Needs: level " + v.UnlockLevel + "  •  " + v.Price.ToString("N0") + " coins" +
                    (v.Trophies > 0 ? "  •  " + v.Trophies + " trophies" : "") + (v.Tokens > 0 ? "  •  " + v.Tokens + " tokens" : ""), 36, 606, 640, 25, Ui.Faint);
                Ui.Button(side, why == null ? "UNLOCK" : why.ToUpperInvariant(), 36, 652, 628, 64, why == null ? Ui.Gold : Ui.Faint,
                    () => { if (C.Unlock(v.Id)) { C.Select(v.Id); Refresh(); Say(v.Name + " unlocked!"); } else Say(C.WhyLocked(v)); }, 30);
            }
            else
            {
                bool chosen = C.Active.selected == v.Id;
                Ui.Button(side, chosen ? "SELECTED" : "SELECT", 36, 652, 300, 64, chosen ? Ui.Green : Ui.Pink, () => { C.Select(v.Id); Refresh(); });
                Ui.Button(side, owned.favourite ? "★ FAVOURITE" : "☆ FAVOURITE", 356, 652, 308, 64, owned.favourite ? Ui.Gold : Ui.Purple, () => { owned.favourite = !owned.favourite; Refresh(); }, 28);
            }

            Browser(v);
        }

        void Stats(RectTransform side, VehicleSpec v, Owned owned)
        {
            VehicleSpec other = VehicleCatalog.Find(compare);
            string[] names = { "Speed", "Acceleration", "Handling", "Braking", "Nitro" };
            int[] mine = { v.Speed, v.Acceleration, v.Handling, v.Braking, v.Nitro };
            int[] theirs = other == null ? null : new[] { other.Speed, other.Acceleration, other.Handling, other.Braking, other.Nitro };
            for (int i = 0; i < 5; i++)
            {
                float y = 100 + i * 64;
                Line(side, names[i], 40, y, 200);
                Ui.Bar(side, 240, y + 13, 320, 15, mine[i] / 100f, i % 2 == 0 ? Ui.Cyan : Ui.Pink);
                if (theirs != null) Ui.Bar(side, 240, y + 33, 320, 7, theirs[i] / 100f, Ui.Gold);
                string delta = theirs == null ? "" : (mine[i] >= theirs[i] ? " +" : " ") + (mine[i] - theirs[i]);
                Line(side, mine[i] + delta, 575, y, 120, 26);
            }
            Performance p = Rules.Perform(v, owned);
            Line(side, "Top speed " + Mathf.RoundToInt(p.TopSpeed * 3.6f) + " km/h    Nitro " + p.NitroSeconds.ToString("0.0") + " s    Strength " + Mathf.RoundToInt(p.Durability), 40, 432, 640, 25, Ui.Faint);
            if (other != null) Line(side, "Gold bars: " + other.Name, 40, 474, 480, 24, Ui.Gold);
            Ui.Button(side, other == null ? "COMPARE FROM THIS" : "CLEAR COMPARISON", 36, 520, 628, 58, Ui.Purple,
                () => { compare = other == null ? v.Id : null; Open("Garage"); if (compare != null) Say("Now open another vehicle to compare"); }, 27);
        }

        void Upgrades(RectTransform side, VehicleSpec v, Owned owned)
        {
            Performance now = Rules.Perform(v, owned);
            for (int i = 0; i < 9; i++)
            {
                Part part = (Part)i;
                int level = owned.parts[i];
                float y = 90 + i * 60;
                Line(side, part.ToString(), 34, y + 4, 200, 26);
                for (int k = 0; k < Career.MaxPart; k++) Ui.Solid(Ui.Child(side, "Pip", 214 + k * 25, y + 12, 20, 18), k < level ? Ui.Cyan : new Color(0, 0, 0, 0.6f));
                if (level >= Career.MaxPart) { Line(side, "MAX", 540, y + 4, 120, 27, Ui.Green); continue; }
                owned.parts[i]++;
                Performance next = Rules.Perform(v, owned);
                owned.parts[i]--;
                Line(side, Gain(now, next), 346, y + 6, 170, 20, Ui.Green);
                int cost = Career.UpgradeCost(v, level);
                Ui.Button(side, cost.ToString("N0"), 526, y, 140, 48, D.coins >= cost ? Ui.Gold : Ui.Faint,
                    () => { if (C.Upgrade(v.Id, part)) { Refresh(); Say(part + " upgraded"); } else Say("Not enough coins"); }, 24);
            }
        }

        static string Gain(Performance a, Performance b)
        {
            if (b.TopSpeed - a.TopSpeed > 0.4f) return "+" + ((b.TopSpeed - a.TopSpeed) * 3.6f).ToString("0.0") + " km/h";
            if (b.NitroSeconds > a.NitroSeconds) return "+" + (b.NitroSeconds - a.NitroSeconds).ToString("0.00") + " s nitro";
            if (b.Durability > a.Durability) return "+" + Mathf.RoundToInt(b.Durability - a.Durability) + " strength";
            if (b.Acceleration - a.Acceleration > 0.05f) return "+" + (b.Acceleration - a.Acceleration).ToString("0.0") + " accel";
            if (b.Braking - a.Braking > 0.05f) return "+" + (b.Braking - a.Braking).ToString("0.0") + " braking";
            if (b.TurnRate - a.TurnRate > 0.05f) return "+" + (b.TurnRate - a.TurnRate).ToString("0.0") + " steering";
            return "+" + (b.Grip - a.Grip).ToString("0.00") + " grip";
        }

        void Styles(RectTransform side, VehicleSpec v, Owned owned)
        {
            Line(side, "Paint", 40, 90, 200);
            for (int i = 0; i < Paints.Length; i++) Swatch(side, 40 + (i % 6) * 104, 132 + (i / 6) * 62, Kit.Rgb(Paints[i]), owned.paint == Paints[i], Paints[i], c => owned.paint = c);
            Line(side, "Neon lights", 40, 262, 300);
            for (int i = 0; i < Neons.Length; i++) Swatch(side, 40 + i * 104, 304, Neons[i] == 0 ? new Color(0.1f, 0.1f, 0.12f) : Kit.Rgb(Neons[i]), owned.neon == Neons[i], Neons[i], c => owned.neon = c);
            Choice(side, 380, "Rims", new[] { "Five", "Six", "Mesh", "Gold", "Black" }, owned.rims, n => owned.rims = n);
            Choice(side, 465, "Spoiler", new[] { "Stock", "Lip", "Wing", "GT" }, owned.spoiler, n => owned.spoiler = n);
            if (!v.IsBike) Choice(side, 550, "Body kit", new[] { "Stock", "Sport", "Race" }, owned.kit, n => owned.kit = n);
        }

        void Swatch(Transform side, float x, float y, Color colour, bool chosen, uint value, Action<uint> apply)
        {
            var r = Ui.Child(side, "Colour", x, y, 88, 48);
            Ui.Panel(r, chosen ? Color.white : new Color(1, 1, 1, 0.25f), colour, 10, chosen ? 12 : 2);
            if (value == 0) Ui.Text(r, "OFF", 22, Color.white);
            Ui.Press(r, () => { apply(value); Refresh(); });
        }

        void Choice(Transform side, float y, string title, string[] names, int chosen, Action<int> apply)
        {
            Line(side, title, 40, y + 10, 150);
            float w = 470f / names.Length;
            for (int i = 0; i < names.Length; i++)
            {
                int n = i;
                Ui.Button(side, names[i], 188 + i * (w + 4), y, w - 6, 54, chosen == i ? Ui.Pink : Ui.Purple, () => { apply(n); Refresh(); }, 23);
            }
        }

        void Browser(VehicleSpec v)
        {
            RectTransform bar = Ui.Rect(screen, "Collection", 262, 880, 1713, 222, 0.5f, 0);
            Ui.Panel(bar, Ui.Purple, new Color(0.03f, 0.045f, 0.13f, 0.9f), 18, 10);
            int count = Enum.GetValues(typeof(Category)).Length;
            var list = new List<VehicleSpec>();
            foreach (VehicleSpec s in VehicleCatalog.All) if (s.Category == category) list.Add(s);
            int pages = Math.Max(1, (list.Count + 6) / 7);
            if (page < 0) page = Math.Max(0, list.IndexOf(v)) / 7;
            page = Mathf.Clamp(page, 0, pages - 1);
            Ui.Button(bar, "<", 30, 8, 76, 46, Ui.Cyan, () => { category = (Category)(((int)category + count - 1) % count); page = 0; Open("Garage"); }, 26);
            Ui.Label(bar, Spaced(category.ToString()) + "  (" + ((int)category + 1) + "/" + count + ")", 116, 8, 420, 46, 30, Color.white, TextAnchor.MiddleCenter);
            Ui.Button(bar, ">", 546, 8, 76, 46, Ui.Cyan, () => { category = (Category)(((int)category + 1) % count); page = 0; Open("Garage"); }, 26);
            Ui.Label(bar, "Owned " + D.garage.Count + " of " + VehicleCatalog.All.Count, 660, 8, 420, 46, 27, Ui.Faint);
            if (pages > 1) Ui.Button(bar, "More  " + (page + 1) + "/" + pages, 1450, 8, 230, 46, Ui.Purple, () => { page = (page + 1) % pages; Open("Garage"); }, 24);
            for (int i = 0; i < 7 && page * 7 + i < list.Count; i++)
                VehicleCard(bar, list[page * 7 + i], 26 + i * 239, 66, 228, 142, list[page * 7 + i].Id == v.Id);
        }

        // ---------------------------------------------------------------- racing screens

        void Races()
        {
            RectTransform w = Window("Races");
            for (int i = 0; i < Rules.Modes.Length; i++)
            {
                ModeRule m = Rules.Modes[i];
                RectTransform r = Ui.Child(w, m.Title, 30 + (i % 3) * 558, 94 + (i / 3) * 214, 540, 196);
                Color colour = m.Mode == Mode.Championship || m.Mode == Mode.Boss ? Ui.Gold : i % 2 == 0 ? Ui.Cyan : Ui.Pink;
                Ui.Panel(r, colour, new Color(colour.r * 0.15f, colour.g * 0.15f, colour.b * 0.28f, 0.92f), 24, 9);
                Ui.Glow(Line(r, m.Title, 36, 14, 480, 38), colour);
                Line(r, m.Objective, 36, 72, 480, 24, Ui.Faint);
                Line(r, m.Mode == Mode.FreeRoam ? "No energy, no prize" : "Energy " + m.Energy + "    Win: " + m.Coins.ToString("N0") + " coins, " + m.Xp + " XP", 36, 118, 480, 24, Ui.Gold);
                Line(r, m.Opponents > 0 ? m.Opponents + " opponents" + (m.Laps > 1 ? "  •  " + m.Laps + " laps" : "") : "Solo", 36, 152, 480, 21, Ui.Faint);
                Ui.Press(r, () => Race(m.Mode));
            }
        }

        void OpenWorld()
        {
            RectTransform w = Window("Open World");
            Line(w, "Thanjavur: Brihadeeswarar Temple district", 50, 110, 1200, 42, Ui.Gold);
            Line(w, "Real road layout from OpenStreetMap. Walk, get into your selected vehicle and drive freely.", 50, 180, 1500, 29);
            Line(w, "Day and night run continuously; press TIME to move on. Distance and drifts count toward missions.", 50, 226, 1500, 29);
            Line(w, "Vehicle: " + VehicleCatalog.Find(C.Active.selected).Name, 50, 296, 900, 32, Ui.Cyan);
            Ui.Button(w, "ENTER THANJAVUR", 50, 366, 620, 110, Ui.Pink, () => GameState.Go(GameState.WorldScene), 46);
            Line(w, "Race venues (through the Races screen): neon city circuit, drag strip, off-road dirt loop.", 50, 530, 1500, 27, Ui.Faint);
            Line(w, "Other regions (mountains, desert, snow, coast, forest, underground) are not built yet.", 50, 576, 1500, 27, Ui.Faint);
        }

        void CareerScreen()
        {
            RectTransform w = Window("Career");
            Line(w, "Races finished " + D.racesFinished + "      Wins " + D.wins + "      Championships " + D.championships + "      Trophies " + D.trophies +
                "      Tokens " + D.tokens + "      Driven " + (D.metresDriven / 1000f).ToString("0.0") + " km", 44, 96, 1620, 29, Ui.Cyan);
            Line(w, "Next vehicles", 44, 168, 600, 36, Ui.Gold);
            var next = new List<VehicleSpec>();
            foreach (VehicleSpec s in VehicleCatalog.All) if (C.Find(s.Id) == null) next.Add(s);
            next.Sort((a, b) => a.UnlockLevel != b.UnlockLevel ? a.UnlockLevel - b.UnlockLevel : a.Price - b.Price);
            for (int i = 0; i < 7 && i < next.Count; i++)
            {
                VehicleCard(w, next[i], 30 + i * 239, 226, 228, 150, false);
                Ui.Label(w, C.WhyLocked(next[i]) ?? "Ready to unlock!", 30 + i * 239, 382, 228, 34, 21, C.WhyLocked(next[i]) == null ? Ui.Green : Ui.Faint, TextAnchor.MiddleCenter);
            }
            Line(w, "Race for XP and coins", 44, 460, 600, 36, Ui.Gold);
            Mode[] path = { Mode.Drag, Mode.Street, Mode.TimeTrial, Mode.Circuit, Mode.Boss, Mode.Championship };
            for (int i = 0; i < path.Length; i++)
            {
                Mode m = path[i];
                Ui.Button(w, Rules.For(m).Title, 44 + (i % 3) * 550, 528 + (i / 3) * 112, 526, 92, i % 2 == 0 ? Ui.Cyan : Ui.Pink, () => Race(m), 33);
            }
            Line(w, "Achievements " + D.achievements.Count + " / " + Career.Achievements.Length, 44, 780, 600, 30);
            Ui.Button(w, "VIEW", 480, 772, 220, 62, Ui.Purple, () => Open("Rewards"), 28);
        }

        void Multiplayer()
        {
            RectTransform w = Window("Multiplayer");
            Line(w, "Online play on two phones is not built yet.", 50, 130, 1400, 44, Ui.Gold);
            Line(w, "It needs real networking (planned: Photon Fusion) and a service account. Nothing here pretends to be online.", 50, 210, 1600, 29);
            Line(w, "Available now: couple racing with your partner driven by the computer.", 50, 270, 1600, 29, Ui.Cyan);
            Ui.Button(w, "COUPLE RACE WITH AI PARTNER", 50, 360, 760, 110, Ui.Pink, () => Race(Mode.Street, true), 38);
        }

        void QuestRows(RectTransform w, List<Quest> list, float y, string heading)
        {
            Line(w, heading, 44, y, 600, 34, Ui.Gold);
            for (int i = 0; i < list.Count; i++)
            {
                Quest q = list[i];
                QuestDef d = Career.Definition(q.id);
                if (d == null) continue;
                float row = y + 54 + i * 66;
                Line(w, d.Title, 44, row + 8, 480, 27);
                Ui.Bar(w, 540, row + 22, 420, 14, (float)q.progress / d.Target, q.progress >= d.Target ? Ui.Green : Ui.Cyan);
                Line(w, q.progress.ToString("N0") + " / " + d.Target.ToString("N0"), 980, row + 8, 200, 25, Ui.Faint);
                Line(w, d.Coins + " coins, " + d.Xp + " XP" + (d.Tokens > 0 ? ", " + d.Tokens + " token" : "") + (d.Diamonds > 0 ? ", " + d.Diamonds + " gems" : ""), 1180, row + 10, 340, 21, Ui.Faint);
                bool ready = !q.claimed && q.progress >= d.Target;
                Ui.Button(w, q.claimed ? "DONE" : "CLAIM", 1530, row + 4, 150, 54, ready ? Ui.Pink : Ui.Faint,
                    () => { if (C.Claim(d.Id)) { Refresh(); Say("Reward claimed"); } else Say(q.claimed ? "Already claimed" : "Not finished yet"); }, 25);
            }
        }

        void Missions()
        {
            RectTransform w = Window("Missions");
            QuestRows(w, D.daily, 84, "Daily");
            QuestRows(w, D.weekly, 484, "Weekly");
        }

        void Rewards()
        {
            RectTransform w = Window("Rewards");
            Ui.Button(w, "CLAIM ALL (" + Claimable() + ")", 44, 100, 420, 80, Claimable() > 0 ? Ui.Pink : Ui.Faint, ClaimAll, 34);
            Line(w, "Coins, XP, unlock tokens and diamonds come from races, missions, levels and achievements.", 500, 122, 1180, 26, Ui.Faint);
            for (int i = 0; i < Career.Achievements.Length; i++)
            {
                Achievement a = Career.Achievements[i];
                bool done = D.achievements.Contains(a.Id);
                float y = 220 + i * 88;
                Ui.Icon(w, done ? Ui.Trophy : Ui.Lock, 52, y + 8, 40, done ? Ui.Gold : Ui.Faint);
                Line(w, a.Title, 130, y + 12, 700, 31, done ? Color.white : Ui.Faint);
                Line(w, a.Coins.ToString("N0") + " coins" + (a.Diamonds > 0 ? ", " + a.Diamonds + " gems" : "") + (done ? "   ✓ paid" : ""), 900, y + 14, 700, 27, done ? Ui.Green : Ui.Gold);
            }
        }

        void Shop()
        {
            RectTransform w = Window("Shop");
            Line(w, "Only diamonds earned by playing. No real money is used anywhere in this game.", 50, 100, 1500, 29, Ui.Faint);
            Offer(w, 50, "Full energy", Career.RefillPrice + " diamonds", Ui.Bolt, () => C.BuyEnergy(), "Energy is full or diamonds are short");
            Offer(w, 600, "1 unlock token", Career.TokenPrice + " diamonds", Ui.Star, () => C.BuyToken(), "Not enough diamonds");
            Offer(w, 1150, Career.CoinPack.ToString("N0") + " coins", Career.CoinPackPrice + " diamonds", Ui.Coin, () => C.BuyCoins(), "Not enough diamonds");
        }

        void Offer(Transform w, float x, string title, string price, string icon, Func<bool> buy, string refused)
        {
            RectTransform r = Ui.Child(w, title, x, 190, 510, 480);
            Ui.Panel(r, Ui.Cyan, Ui.Navy, 24, 10);
            Ui.Icon(r, icon, 175, 50, 130, Ui.Gold);
            Ui.Label(r, title, 0, 235, 510, 60, 42, Color.white, TextAnchor.MiddleCenter);
            Ui.Label(r, price, 0, 296, 510, 46, 31, Ui.Cyan, TextAnchor.MiddleCenter);
            Ui.Button(r, "EXCHANGE", 95, 370, 320, 76, Ui.Pink, () => { if (buy()) { Refresh(); Say(title + " added"); } else Say(refused); }, 32);
        }

        void Events()
        {
            RectTransform w = Window("Events");
            Line(w, "Couple Racing Event", 50, 100, 900, 46, Ui.Pink);
            Line(w, "Race together: your partner drives beside you. Stay close to fill COUPLE SYNC, then fire it for a shared boost.", 50, 176, 1600, 29);
            Ui.Button(w, "COUPLE STREET RACE", 50, 260, 640, 110, Ui.Pink, () => Race(Mode.Street, true), 40);
            Ui.Button(w, "COUPLE CHAMPIONSHIP", 730, 260, 640, 110, Ui.Gold, () => Race(Mode.Championship, true), 40);
            Line(w, "Royal vehicles", 50, 440, 600, 36, Ui.Gold);
            VehicleCard(w, VehicleCatalog.Find(VehicleCatalog.KingRide), 50, 510, 420, 270, false);
            VehicleCard(w, VehicleCatalog.Find(VehicleCatalog.QueenRide), 510, 510, 420, 270, false);
        }

        void Couple()
        {
            RectTransform w = Window("King & Queen");
            Player[] board = D.king.level > D.queen.level || D.king.level == D.queen.level && D.king.xp >= D.queen.xp ? new[] { D.king, D.queen } : new[] { D.queen, D.king };
            Line(w, "Couple leaderboard", 50, 100, 700, 36, Ui.Gold);
            for (int i = 0; i < 2; i++)
            {
                Player p = board[i];
                int wins = 0, races = 0;
                foreach (RaceRecord r in D.history) if (r.who == p.title) { races++; if (r.position == 1 && r.coins > 0) wins++; }
                Line(w, (i + 1) + ".  " + p.title + " " + p.name + "     Level " + p.level + "     XP " + p.xp + "     Recent races " + races + " (first place " + wins + ")     Drives: " +
                    VehicleCatalog.Find(p.selected).Name, 60, 172 + i * 70, 1620, 29, p == D.king ? Ui.Cyan : Ui.Pink);
            }
            Line(w, "Shared garage: " + D.garage.Count + " vehicles      Shared coins: " + D.coins.ToString("N0"), 50, 340, 1200, 31);
            Line(w, "Matching couple skin: paints both drivers' selected vehicles with blue and pink neon.", 50, 410, 1500, 27, Ui.Faint);
            Ui.Button(w, "APPLY COUPLE SKINS", 50, 470, 560, 86, Ui.Pink, () =>
            {
                Skin(D.king.selected, 0x1456C8u, 0x20C8FFu);
                if (D.queen.selected == D.king.selected) { Refresh(); Say("Both drive the same vehicle; King's blue applied"); return; }
                Skin(D.queen.selected, 0xFF3FA4u, 0xFF30B0u);
                Refresh(); Say("Couple skins applied");
            }, 33);
            Line(w, "Tap a name card at the top to change who is driving.", 50, 590, 1200, 27, Ui.Faint);
        }

        void Skin(string id, uint paint, uint neon) { Owned o = C.Find(id); if (o != null) { o.paint = paint; o.neon = neon; } }

        void History()
        {
            RectTransform w = Window("Race Log");
            if (D.history.Count == 0) Line(w, "No races yet. Your results will appear here.", 50, 120, 1200, 31, Ui.Faint);
            for (int i = 0; i < 13 && i < D.history.Count; i++)
            {
                RaceRecord r = D.history[i];
                VehicleSpec v = VehicleCatalog.Find(r.vehicle);
                Line(w, Rules.For((Mode)Enum.Parse(typeof(Mode), r.mode)).Title, 50, 100 + i * 64, 400, 28);
                Line(w, r.coins > 0 ? "Place " + r.position + " / " + r.racers : "Not completed", 480, 100 + i * 64, 280, 28, r.coins > 0 ? Ui.Cyan : Ui.Faint);
                Line(w, r.seconds.ToString("0.0") + " s", 780, 100 + i * 64, 160, 28, Ui.Faint);
                Line(w, (v == null ? "" : v.Name) + "  (" + r.who + ")", 960, 100 + i * 64, 450, 26);
                Line(w, "+" + r.coins + " coins  +" + r.xp + " XP", 1420, 100 + i * 64, 280, 26, Ui.Gold);
            }
        }

        void SettingsScreen()
        {
            RectTransform w = Window("Settings");
            Settings s = D.settings;
            Choice(w, 120, "Graphics", new[] { "Smooth", "Balanced", "Detailed" }, s.quality, n => { s.quality = n; GameState.Apply(); });
            Choice(w, 215, "Sound", new[] { "Off", "Low", "Mid", "High" }, Mathf.RoundToInt(s.effects * 3), n => { s.effects = n / 3f; AudioListener.volume = s.effects; });
            Choice(w, 310, "Camera", new[] { "Chase", "Far", "Hood" }, s.camera, n => s.camera = n);
            Choice(w, 405, "Steering", new[] { "Buttons", "Tilt" }, s.tilt ? 1 : 0, n => s.tilt = n == 1);
            Choice(w, 500, "Driver", new[] { "King", "Queen" }, D.queenActive ? 1 : 0, n => D.queenActive = n == 1);
            Line(w, "Keyboard: WASD or arrows, Space handbrake, Shift nitro, C camera. A game controller also works.", 50, 640, 1550, 27, Ui.Faint);
            Line(w, "Progress is saved on this phone after every change and race.", 50, 690, 1500, 27, Ui.Faint);
            Line(w, "Map data © OpenStreetMap contributors (ODbL). Textures: ambientCG (CC0). Font: Rajdhani (OFL). Icons: Material (Apache 2.0).", 50, 760, 1600, 23, Ui.Faint);
        }
    }
}
