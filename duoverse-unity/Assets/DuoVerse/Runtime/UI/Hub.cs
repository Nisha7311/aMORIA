using System;
using System.Collections.Generic;
using DuoVerse.Core.Racing;
using UnityEngine;
using UnityEngine.UI;

namespace DuoVerse
{
    /// <summary>The dashboard and every menu screen. Screens are rebuilt from the saved
    /// career each time, so what is shown is always the real state.</summary>
    public partial class Hub : MonoBehaviour
    {
        public Showroom showroom;

        Transform top, screen;
        Canvas canvas;
        Text toast;
        float toastUntil;
        string current = "Home";
        bool built;

        Career C { get { return GameState.Career; } }
        SaveData D { get { return GameState.Career.Data; } }

        void Start()
        {
            Time.timeScale = 1f;
            GameState.Apply();
            AudioListener.volume = GameState.Effects;
            Assemble(GameState.HubScreen);
            C.Refresh(DateTime.Now);
            GameState.Save();
            if (Career.IsPlaceholderName(C.Active.name)) Say("Set your name in Settings (gear button)");
        }

        public void Assemble(string first)
        {
            if (!built)
            {
                built = true;
                showroom.Assemble();
                canvas = Ui.CreateCanvas(gameObject);
                Transform shade = Ui.Fill(transform, "Shade", new Color(0, 0, 0, 0), false);
                top = Layer("Persistent");
                screen = Layer("Screen");
                var holder = Ui.Rect(transform, "Toast", 600, 880, 800, 70, 0.5f, 0);
                toast = Ui.Text(holder, "", 34, Color.white);
                Ui.Glow(toast, Ui.Pink, 3);
            }
            Open(first);
        }

        Transform Layer(string name)
        {
            RectTransform r = Ui.Fill(transform, name, new Color(0, 0, 0, 0), false);
            return r;
        }

        void Say(string message) { toast.text = message; toastUntil = Time.unscaledTime + 2.8f; toast.transform.parent.SetAsLastSibling(); }

        void Update()
        {
            if (toast != null && toast.text.Length > 0 && Time.unscaledTime > toastUntil) toast.text = "";
            WatchRoom();
            if (Input.GetKeyDown(KeyCode.Escape)) { if (current != "Home") Open("Home"); else AmoriaBridge.Exit(); }
        }

        void OnApplicationPause(bool paused) { if (paused) GameState.Save(); }

        static void Clear(Transform t)
        {
            for (int i = t.childCount - 1; i >= 0; i--)
            {
                GameObject child = t.GetChild(i).gameObject;
                child.transform.SetParent(null, false);
                if (Application.isPlaying) Destroy(child); else DestroyImmediate(child);
            }
        }

        public void Open(string name)
        {
            bool changed = name != current;
            current = name;
            GameState.HubScreen = name;
            Clear(top);
            Clear(screen);
            showroom.inspecting = name == "Garage";
            if (name == "Garage" && inspect == null) inspect = C.Active.selected;
            VehicleSpec on = VehicleCatalog.Find(name == "Garage" ? inspect : C.Active.selected);
            showroom.Show(on, C.Find(on.Id));
            showroom.Names();
            if (changed) showroom.Frame(!Application.isPlaying);
            TopBar();
            Navigation();
            switch (name)
            {
                case "Garage": Garage(); break;
                case "Races": Races(); break;
                case "Open World": OpenWorld(); break;
                case "Career": CareerScreen(); break;
                case "Multiplayer": Multiplayer(); break;
                case "Missions": Missions(); break;
                case "Rewards": Rewards(); break;
                case "Shop": Shop(); break;
                case "Events": Events(); break;
                case "Settings": SettingsScreen(); break;
                case "History": History(); break;
                case "Couple": Couple(); break;
                default: HomeScreen(); break;
            }
            if (changed && Application.isPlaying && name != "Home" && screen.childCount > 0) screen.GetChild(0).gameObject.AddComponent<Appear>();
        }

        void Refresh() { GameState.Save(); Open(current); }

        // ---------------------------------------------------------------- persistent

        void TopBar()
        {
            PlayerCard(D.king, 12, 380, Ui.Cyan, false);
            Ui.Icon(Ui.Rect(top, "Couple link", 398, 30, 56, 56, 0, 1), Ui.Heart, 0, 0, 44, Ui.Pink);
            PlayerCard(D.queen, 458, 390, Ui.Pink, true);
            Wallet(905, 245, Ui.Coin, Ui.Gold, D.coins.ToString("N0"));
            Wallet(1172, 215, Ui.Gem, Ui.Cyan, D.diamonds.ToString("N0"));
            Wallet(1410, 232, Ui.Bolt, Ui.Gold, D.energy + "/" + Career.MaxEnergy);
            Square(1668, 76, Ui.People, Ui.Cyan, () => Open("Couple"), false);
            Square(1768, 72, Ui.Mail, Ui.Cyan, () => Open("History"), false);
            Square(1855, 66, Ui.Gear, Ui.Cyan, () => Open("Settings"), false);
            bool online = Application.internetReachability != NetworkReachability.NotReachable;
            Square(1928, 64, Ui.Wifi, online ? Ui.Green : Ui.Faint, () => { if (online) Open("Multiplayer"); else Say("Offline. Everything except online rooms works offline."); }, false);
        }

        void PlayerCard(Player p, float x, float width, Color colour, bool queen)
        {
            RectTransform card = Ui.Rect(top, queen ? "Second player" : "First player", x, 14, width, 96, 0, 1);
            Ui.Panel(card, colour, D.queenActive == queen ? new Color(colour.r * 0.22f, colour.g * 0.18f, colour.b * 0.35f, 0.92f) : Ui.Navy, 18, D.queenActive == queen ? 14 : 6);
            var face = Ui.Child(card, "Portrait", 10, 8, 80, 80);
            Ui.Panel(face, colour, Ui.Deep, 0, 8);
            Ui.Icon(face, queen ? Ui.HeartFull : Ui.Star, 16, 16, 38, colour);
            Ui.Label(card, p.name, 108, 6, 230, 40, p.name.Length > 12 ? 25 : 34, Color.white).supportRichText = false;
            Ui.Label(card, "Lv. " + p.level, width - 100, 10, 90, 34, 25, Ui.Faint, TextAnchor.MiddleRight);
            Ui.Bar(card, 110, 50, width - 140, 14, (float)p.xp / Career.XpToNext(p.level), colour);
            Ui.Label(card, "XP   " + p.xp.ToString("N0") + " / " + Career.XpToNext(p.level).ToString("N0"), 110, 66, width - 130, 26, 21, Ui.Faint);
            Ui.Press(card, () => { D.queenActive = queen; inspect = null; GameState.Save(); Open(current); Say("This phone is now " + p.name); });
        }

        void Wallet(float x, float width, string icon, Color colour, string value)
        {
            RectTransform r = Ui.Rect(top, "Wallet", x, 34, width, 54, 0.5f, 1);
            Ui.Panel(r, Ui.Purple, Ui.Navy, 16, 6);
            Ui.Icon(r, icon, 16, 5, 36, colour);
            Ui.Label(r, value, 66, 0, width - 118, 54, 31, Color.white, TextAnchor.MiddleCenter);
            Ui.Icon(r, Ui.Plus, width - 52, 8, 31, Color.white);
            Ui.Press(r, () => Open("Shop"));
        }

        void Square(float x, float width, string icon, Color colour, Action action, bool badge)
        {
            RectTransform r = Ui.Rect(top, "Button", x, 32, width, 58, 1, 1);
            Ui.Panel(r, Ui.Purple, Ui.Navy, 4, 6);
            Ui.Icon(r, icon, width / 2 - 23, 6, 37, colour);
            Ui.Press(r, action);
        }

        void Navigation()
        {
            string[] names = { "Home", "Garage", "Races", "Open World", "Career", "Multiplayer", "Missions", "Rewards", "Shop", "Events" };
            string[] icons = { Ui.Home, Ui.Car, Ui.Flag, Ui.Map, Ui.Trophy, Ui.People, Ui.Target, Ui.Gift, Ui.Cart, Ui.Calendar };
            for (int i = 0; i < names.Length; i++)
            {
                string name = names[i];
                bool on = name == current;
                RectTransform r = Ui.Rect(top, name, 12, 148 + i * 75.4f, 222, 66, 0, 1);
                Ui.Panel(r, on ? Ui.Pink : new Color(0.25f, 0.55f, 0.95f, 0.8f), on ? new Color(0.55f, 0.05f, 0.45f, 0.92f) : Ui.Navy, 6, on ? 16 : 5);
                Ui.Icon(r, icons[i], 16, 12, 34, on ? Color.white : new Color(0.7f, 0.82f, 1f));
                Ui.Label(r, name, 66, 0, 156, 66, 27, Color.white);
                if (name == "Rewards" && Claimable() > 0) Badge(r, 200, -8, Claimable().ToString());
                Ui.Press(r, () => Open(name));
            }
        }

        static void Badge(Transform parent, float x, float y, string text)
        {
            var b = Ui.Child(parent, "Badge", x, y, 30, 30);
            Ui.Panel(b, Ui.Red, Ui.Red, 0, 6);
            Ui.Text(b, text, 20, Color.white);
        }

        int Claimable()
        {
            int n = 0;
            foreach (List<Quest> list in new[] { D.daily, D.weekly })
                foreach (Quest q in list) { QuestDef d = Career.Definition(q.id); if (d != null && !q.claimed && q.progress >= d.Target) n++; }
            return n;
        }

        // ---------------------------------------------------------------- home

        void HomeScreen()
        {
            RectTransform logo = Ui.Rect(screen, "Title", 262, 142, 470, 190, 0, 1);
            Title(logo, "ULTIMATE", 8, 54, Ui.Cyan);
            Title(logo, "RACING", 50, 108, Ui.Pink);
            Title(logo, "UNIVERSE", 140, 50, Ui.Cyan);

            if (AmoriaBridge.FromAmoria)
            {
                RectTransform back = Ui.Rect(screen, "Back to Amoria", 262, 345, 280, 70, 0, 1);
                Ui.Panel(back, Ui.Gold, Ui.Navy, 16, 12);
                Ui.Text(back, "\u00ab  AMORIA", 34, Color.white, TextAnchor.MiddleCenter, true);
                Ui.Press(back, AmoriaBridge.Exit);
            }

            RectTransform banner = Ui.Rect(screen, "Couple event", 1515, 132, 460, 134, 1, 1);
            Ui.Panel(banner, Ui.Pink, new Color(0.18f, 0.03f, 0.25f, 0.9f), 18, 16);
            Ui.Icon(banner, Ui.Heart, 330, 14, 84, Ui.Pink);
            Ui.Glow(Ui.Label(banner, "Couple\nRacing Event", 34, 4, 320, 126, 40, Color.white), Ui.Pink, 3);
            Ui.Press(banner, () => Open("Events"));

            int done = 0;
            foreach (Quest q in D.daily) { QuestDef d = Career.Definition(q.id); if (d != null && q.progress >= d.Target) done++; }
            Card(1652, 296, 323, "Daily Missions", done + "/" + D.daily.Count, (float)done / Math.Max(1, D.daily.Count), Ui.Cyan, Ui.List, () => Open("Missions"));
            int weekly = 0;
            foreach (Quest q in D.weekly) { QuestDef d = Career.Definition(q.id); if (d != null && q.progress >= d.Target) weekly++; }
            TimeSpan left = TimeSpan.FromDays(7 - (DateTime.Now.Ticks / (double)TimeSpan.TicksPerDay) % 7);
            Card(1670, 390, 305, "Weekly Challenge", weekly + "/" + D.weekly.Count + "  " + left.Days + "d " + left.Hours + "h", -1, Ui.Purple, Ui.Trophy, () => Open("Missions"));
            Player p = C.Active;
            Card(1660, 484, 315, "Career Level", "Lv. " + p.level, (float)p.xp / Career.XpToNext(p.level), Ui.Gold, Ui.Medal, () => Open("Career"));

            int ready = Claimable();
            RectTransform claim = Ui.Rect(screen, "Claim", 1770, 604, 205, 60, 1, 1);
            Ui.Panel(claim, ready > 0 ? Ui.Pink : Ui.Faint, ready > 0 ? new Color(0.5f, 0.08f, 0.4f, 0.92f) : Ui.Navy, 16, ready > 0 ? 18 : 6);
            Ui.Icon(claim, Ui.Gift, 26, 8, 36, Ui.Gold);
            Ui.Label(claim, "Claim", 84, 0, 110, 60, 34, Color.white);
            if (ready > 0) Badge(claim, 188, -10, ready.ToString());
            Ui.Press(claim, ClaimAll);

            string[] modes = { "Open World", "Career Mode", "Quick Race", "Multiplayer", "Championship" };
            string[] icons = { Ui.Map, Ui.Trophy, Ui.Flag, Ui.Globe, Ui.Trophy };
            Action[] actions =
            {
                () => Open("Open World"), () => Open("Career"), () => Race(Mode.Street), () => Open("Multiplayer"), () => Race(Mode.Championship)
            };
            float[] xs = { 360, 685, 1010, 1300, 1580 }, ws = { 340, 315, 280, 270, 290 };
            for (int i = 0; i < modes.Length; i++)
            {
                Color colour = i == 4 ? Ui.Gold : i == 3 ? Ui.Purple : Ui.Cyan;
                RectTransform r = Ui.Rect(screen, modes[i], xs[i], 760, ws[i] - 12, 132, 0.5f, 0);
                Ui.Panel(r, colour, new Color(colour.r * 0.2f, colour.g * 0.2f, colour.b * 0.33f, 0.86f), 30, 10);
                Ui.Icon(r, icons[i], ws[i] / 2 - 44, 6, 60, i == 4 ? Ui.Gold : Color.white);
                Ui.Glow(Ui.Label(r, modes[i], 0, 80, ws[i] - 12, 48, 36, Color.white, TextAnchor.MiddleCenter), colour);
                Ui.Press(r, actions[i]);
            }
            Cycle(268, -1);
            Cycle(1892, 1);

            RectTransform garage = Ui.Rect(screen, "My Garage", 28, 912, 1465, 196, 0.5f, 0);
            Ui.Panel(garage, new Color(0.3f, 0.6f, 1f, 0.8f), new Color(0.03f, 0.05f, 0.14f, 0.82f), 18, 8);
            Ui.Label(garage, "My Garage  (" + D.garage.Count + " / " + VehicleCatalog.All.Count + ")", 34, 2, 500, 46, 31, Color.white);
            List<VehicleSpec> strip = Milestones();
            for (int i = 0; i < strip.Count; i++) VehicleCard(garage, strip[i], 62 + i * 230, 50, 218, 134, strip[i].Id == C.Active.selected);
            Ui.Press(Strip(garage, Ui.Right, 1420, 82), () => Open("Garage"));
            Ui.Press(Strip(garage, Ui.Left, 4, 82), () => Cycle(-1));

            RectTransform play = Ui.Rect(screen, "Play", 1545, 966, 420, 132, 1, 0);
            Ui.Panel(play, Ui.Pink, new Color(0.7f, 0.07f, 0.55f, 0.95f), 40, 26);
            Ui.Glow(Ui.Text(play, "PLAY  »", 80, Color.white, TextAnchor.MiddleCenter, true), Ui.Pink, 4);
            Ui.Press(play, () => Race(Mode.Street));
        }

        RectTransform Strip(Transform parent, string icon, float x, float y)
        {
            var r = Ui.Child(parent, "Arrow", x, y, 52, 70);
            Ui.Icon(r, icon, -2, 4, 52, Ui.Cyan);
            return r;
        }

        void Cycle(float x, int step)
        {
            RectTransform r = Ui.Rect(screen, "Cycle", x, 786, 70, 90, 0.5f, 0);
            Ui.Icon(r, step < 0 ? Ui.Left : Ui.Right, -6, 4, 72, Ui.Cyan);
            Ui.Press(r, () => Cycle(step));
        }

        /// <summary>Drives the next vehicle already in the garage.</summary>
        void Cycle(int step)
        {
            int at = D.garage.FindIndex(o => o.id == C.Active.selected);
            if (D.garage.Count < 2) { Say("Unlock more vehicles in the garage"); return; }
            C.Select(D.garage[(at + step + D.garage.Count) % D.garage.Count].id);
            Refresh();
        }

        /// <summary>The selected vehicle followed by the next goals of different kinds.</summary>
        List<VehicleSpec> Milestones()
        {
            var list = new List<VehicleSpec> { VehicleCatalog.Find(C.Active.selected) };
            string[] goals = { "sbike-puyal-200", "sports-veera-gt", "super-silambam", "hyper-brahma-w16", "monster-yaanai" };
            foreach (string id in goals)
                if (id != C.Active.selected) list.Add(VehicleCatalog.Find(id));
            if (list.Count > 6) list.RemoveRange(6, list.Count - 6);
            return list;
        }

        void VehicleCard(Transform parent, VehicleSpec v, float x, float y, float w, float h, bool chosen)
        {
            Owned owned = C.Find(v.Id);
            RectTransform r = Ui.Child(parent, v.Id, x, y, w, h);
            Ui.Panel(r, chosen ? Ui.Gold : owned != null ? Ui.Cyan : new Color(0.5f, 0.4f, 0.85f, 0.8f), Ui.Navy, 8, chosen ? 12 : 4);
            var art = Ui.Child(r, "Picture", 12, 8, w - 24, h - 40);
            var raw = art.gameObject.AddComponent<RawImage>();
            raw.texture = Thumbnails.For(v, owned);
            raw.color = owned != null ? Color.white : new Color(0.6f, 0.6f, 0.75f, 1);
            raw.raycastTarget = false;
            Ui.Label(r, "Lv. " + v.UnlockLevel, w - 88, 8, 74, 26, 21, Color.white, TextAnchor.MiddleRight);
            Ui.Label(r, v.Name, 8, h - 34, w - 40, 30, 22, Color.white, TextAnchor.MiddleCenter);
            if (owned == null) Ui.Icon(r, Ui.Lock, w - 34, h - 36, 24, Color.white);
            Ui.Press(r, () => { inspect = v.Id; category = v.Category; page = -1; Open("Garage"); });
        }

        static void Title(Transform parent, string text, float y, float size, Color glow)
        {
            Text t = Ui.Text(Ui.Child(parent, text, 0, y, 470, size + 6), text, size, Color.white, TextAnchor.MiddleCenter, true);
            Ui.Glow(t, glow, 4);
            Ui.Glow(t, new Color(0, 0, 0.1f), 7);
        }

        void Card(float x, float y, float w, string title, string value, float fraction, Color colour, string icon, Action action)
        {
            RectTransform r = Ui.Rect(screen, title, x, y, w, 82, 1, 1);
            Ui.Panel(r, colour, Ui.Navy, 18, 9);
            Ui.Icon(r, icon, 24, 16, 42, Ui.Gold);
            Ui.Label(r, title, 94, 6, w - 100, 34, 27, Color.white);
            if (fraction >= 0)
            {
                Ui.Bar(r, 96, 52, w - 190, 11, fraction, colour);
                Ui.Label(r, value, w - 92, 40, 76, 32, 23, Color.white, TextAnchor.MiddleRight);
            }
            else Ui.Label(r, value, 94, 42, w - 110, 32, 23, Ui.Faint);
            Ui.Press(r, action);
        }

        void ClaimAll()
        {
            int claimed = 0, coins = D.coins;
            for (bool again = true; again;)
            {
                again = false;
                foreach (QuestDef d in Career.Quests) if (C.Claim(d.Id)) { claimed++; again = true; }
            }
            C.CheckAchievements();
            Refresh();
            Say(claimed == 0 ? "Nothing to claim yet. Finish a mission first." : claimed + " rewards: +" + (D.coins - coins).ToString("N0") + " coins");
        }

        void Race(Mode mode, bool couple = false)
        {
            string why = GameState.StartRace(mode, couple);
            if (why != null) Say(why);
        }
    }
}
