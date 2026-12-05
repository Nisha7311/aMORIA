using DuoVerse.Core.Racing;
using UnityEngine;
using UnityEngine.UI;

namespace DuoVerse
{
    /// <summary>On-screen driving controls shared by races and the open world, merged with
    /// keyboard, game controller and tilt.</summary>
    public static class DriveControls
    {
        public static bool Left, Right, Gas, Brake, Nitro, Drift;

        public static void Reset() { Left = Right = Gas = Brake = Nitro = Drift = false; }

        public static DriveInput Read()
        {
            float steer = Input.GetAxisRaw("Horizontal") + (Right ? 1 : 0) - (Left ? 1 : 0);
            float throttle = Input.GetAxisRaw("Vertical") + (Gas ? 1 : 0) - (Brake ? 1 : 0);
            if (GameState.Career.Data.settings.tilt) steer += Mathf.Clamp(Input.acceleration.x * 2.6f, -1f, 1f);
            return new DriveInput
            {
                Steer = Mathf.Clamp(steer, -1f, 1f), Throttle = Mathf.Clamp(throttle, -1f, 1f),
                Drift = Drift || Input.GetKey(KeyCode.Space) || Input.GetKey(KeyCode.JoystickButton1),
                Nitro = Nitro || Input.GetKey(KeyCode.LeftShift) || Input.GetKey(KeyCode.RightShift) || Input.GetKey(KeyCode.JoystickButton0)
            };
        }

        public static bool CameraPressed { get { return Input.GetKeyDown(KeyCode.C) || Input.GetKeyDown(KeyCode.JoystickButton3); } }

        public static RectTransform Pad(Transform parent, string label, float x, float y, float size, Color colour, float ax, System.Action<bool> held)
        {
            RectTransform r = Ui.Rect(parent, label, x, y, size, size * 0.86f, ax, 0);
            Ui.Panel(r, colour, new Color(colour.r * 0.2f, colour.g * 0.2f, colour.b * 0.35f, 0.6f), 22, 14);
            Text words = Ui.Text(r, label, label.Length < 3 ? size * 0.55f : size * 0.19f, Color.white, TextAnchor.MiddleCenter, true);
            if (label == Ui.Left || label == Ui.Right) words.font = Kit.Get.icons;
            Ui.Glow(words, colour);
            Ui.Press(r, null);
            PressFx fx = r.GetComponent<PressFx>();
            fx.down = () => held(true);
            fx.up = () => held(false);
            return r;
        }

        public static void Wheel(Transform parent)
        {
            Pad(parent, Ui.Left, 40, 865, 205, Ui.Cyan, 0, v => Left = v);
            Pad(parent, Ui.Right, 270, 865, 205, Ui.Cyan, 0, v => Right = v);
            Pad(parent, "GAS", 1750, 840, 215, Ui.Green, 1, v => Gas = v);
            Pad(parent, "BRAKE", 1530, 905, 190, Ui.Red, 1, v => Brake = v);
            Pad(parent, "NITRO", 1775, 650, 180, Ui.Pink, 1, v => Nitro = v);
            Pad(parent, "DRIFT", 1560, 720, 165, Ui.Gold, 1, v => Drift = v);
        }
    }

    public partial class RaceDirector
    {
        Canvas canvas;
        Text speed, place, info, big, clockText;
        RectTransform nitroBar, healthBar, syncBar, syncButton, overlay;

        void BuildHud()
        {
            var go = new GameObject("Race HUD");
            canvas = Ui.CreateCanvas(go);
            Transform t = go.transform;
            DriveControls.Reset();
            DriveControls.Wheel(t);

            RectTransform p = Ui.Rect(t, "Position", 24, 20, 330, 116, 0, 1);
            Ui.Panel(p, Ui.Pink, Ui.Navy, 20, 10);
            place = Ui.Text(p, "", 44, Color.white, TextAnchor.MiddleCenter, true);
            RectTransform c = Ui.Rect(t, "Clock", 770, 18, 460, 96, 0.5f, 1);
            Ui.Panel(c, Ui.Cyan, Ui.Navy, 26, 10);
            clockText = Ui.Text(c, "", 38, Color.white);
            info = Ui.Text(Ui.Rect(t, "Objective", 500, 122, 1000, 90, 0.5f, 1), "", 28, Color.white);
            Ui.Glow(info, new Color(0, 0, 0), 2);
            big = Ui.Text(Ui.Rect(t, "Countdown", 600, 205, 800, 240, 0.5f, 0.5f), "", 190, Color.white, TextAnchor.MiddleCenter, true);
            Ui.Glow(big, Ui.Pink, 7);

            RectTransform s = Ui.Rect(t, "Speed", 830, 940, 340, 160, 0.5f, 0);
            Ui.Panel(s, Ui.Purple, Ui.Navy, 30, 12);
            speed = Ui.Text(Ui.Child(s, "Value", 0, 0, 340, 100), "", 70, Color.white, TextAnchor.MiddleCenter, true);
            Ui.Solid(Ui.Child(s, "N", 50, 106, 240, 16), new Color(0, 0, 0, 0.6f));
            nitroBar = Ui.Child(s, "Nitro", 50, 106, 240, 16); Ui.Solid(nitroBar, Ui.Cyan);
            Ui.Solid(Ui.Child(s, "H", 50, 130, 240, 10), new Color(0, 0, 0, 0.6f));
            healthBar = Ui.Child(s, "Health", 50, 130, 240, 10); Ui.Solid(healthBar, Ui.Green);

            Ui.Button(t, "II", 0, 0, 90, 74, Ui.Purple, Pause).SetParent(Ui.Rect(t, "Pause holder", 1885, 24, 90, 74, 1, 1), false);
            Corner(t, "CAM", 1750, () => chase.Next());
            Corner(t, "RESET", 1600, () => { if (!over) ResetPlayer(); });

            if (partner != null)
            {
                syncButton = Ui.Rect(t, "Couple sync", 1530, 505, 430, 100, 1, 0.5f);
                Ui.Panel(syncButton, Ui.Pink, new Color(0.35f, 0.04f, 0.3f, 0.8f), 24, 14);
                Ui.Text(syncButton, "♥ COUPLE SYNC", 34, Color.white, TextAnchor.MiddleCenter, true);
                syncBar = Ui.Child(syncButton, "Fill", 30, 80, 370, 10); Ui.Solid(syncBar, Ui.Pink);
                Ui.Press(syncButton, Sync);
            }
        }

        static void Corner(Transform t, string label, float x, System.Action action)
        {
            RectTransform holder = Ui.Rect(t, label + " holder", x, 24, 130, 74, 1, 1);
            Ui.Button(holder, label, 0, 0, 130, 74, Ui.Purple, action, 28);
        }

        void Sync()
        {
            if (sync < 1f || over) return;
            sync = 0;
            player.boost = 1.28f; player.boostLeft = 4.5f;
            partner.boost = 1.28f; partner.boostLeft = 4.5f;
        }

        void ReadInput()
        {
            if (!over) player.input = DriveControls.Read();
            if (DriveControls.CameraPressed) chase.Next();
            if (partner != null && (Input.GetKeyDown(KeyCode.E) || Input.GetKeyDown(KeyCode.JoystickButton2))) Sync();
            if (Input.GetKeyDown(KeyCode.Escape) || Input.GetKeyDown(KeyCode.JoystickButton7)) Pause();
        }

        void Hud()
        {
            speed.text = Mathf.RoundToInt(Mathf.Abs(player.Forward) * 3.6f) + " <size=30>km/h</size>";
            speed.supportRichText = true;
            nitroBar.sizeDelta = new Vector2(240 * player.NitroLeft, 16);
            healthBar.sizeDelta = new Vector2(240 * player.Health / player.perf.Durability, 10);
            if (syncBar != null) syncBar.sizeDelta = new Vector2(370 * sync, 10);
            big.text = countdown > 1f ? Mathf.CeilToInt(countdown - 1f).ToString() : countdown > 0 ? "GO!" : "";
            Racer me = racers[0];
            string lap = tracker.Loop && tracker.Laps < 50 ? "\nLap " + Mathf.Min(tracker.Laps, me.Lap + 1) + " / " + tracker.Laps : "";
            place.text = racers.Count > 1 && request.Mode != Mode.PoliceChase ? "POS " + tracker.Position(me) + " / " + racers.Count + lap : rule.Title + lap;
            clockText.text = rule.TimeLimit > 0 ? Mathf.Max(0, rule.TimeLimit - clock).ToString("0.0") + " s left" : Time2(clock);
            string text = rule.Objective;
            if (request.Mode == Mode.Drift) text = "Drift score " + Mathf.RoundToInt(player.drift.Score) + " / " + Mathf.RoundToInt(target) + "   (hold DRIFT while turning)";
            if (request.Mode == Mode.TimeTrial) text = "Target " + Time2(target);
            if (request.Mode == Mode.PoliceChase) text = caught > 0.3f ? "POLICE ON YOU! " + Mathf.RoundToInt(caught / 3f * 100) + "%" : "Keep moving until the timer ends";
            if (request.Mode == Mode.Championship) text = "Round " + (request.Round + 1) + " of 3    Your points " + request.Points[0];
            if (request.Online) text = OnlineStatus(text);
            info.text = text;
        }

        static string Time2(float s) { return ((int)s / 60) + ":" + (s % 60).ToString("00.0"); }

        void Overlay(string title, Color colour)
        {
            if (overlay != null) Destroy(overlay.gameObject);
            overlay = Ui.Fill(canvas.transform, "Overlay", new Color(0.01f, 0.01f, 0.05f, 0.72f), true);
            RectTransform box = Ui.Rect(overlay, "Box", 450, 120, 1100, 880);
            Ui.Panel(box, colour, Ui.Deep, 30, 20);
            Ui.Glow(Ui.Label(box, title, 0, 30, 1100, 110, 82, Color.white, TextAnchor.MiddleCenter), colour, 4);
            box.gameObject.AddComponent<Appear>();
        }

        void Pause()
        {
            if (over) return;
            if (Time.timeScale == 0) { Resume(); return; }
            if (overlay != null) { Resume(); return; }
            // An online race cannot be frozen: the partner keeps driving.
            Time.timeScale = request.Online ? 1 : 0;
            Overlay(request.Online ? "MENU" : "PAUSED", Ui.Cyan);
            Transform box = overlay.GetChild(0);
            Ui.Button(box, "RESUME", 300, 260, 500, 110, Ui.Green, Resume, 44);
            if (!request.Online) Ui.Button(box, "RESTART", 300, 400, 500, 110, Ui.Gold, Restart, 44);
            Ui.Button(box, "QUIT RACE", 300, 540, 500, 110, Ui.Pink, Quit, 44);
            Ui.Label(box, request.Online ? "Quitting returns to your room. No prize." : "Restarting costs energy again. Quitting gives no prize.", 0, 700, 1100, 50, 28, Ui.Faint, TextAnchor.MiddleCenter);
        }

        void Resume() { Time.timeScale = 1; if (overlay != null) Destroy(overlay.gameObject); overlay = null; }

        void Restart()
        {
            string why = GameState.StartRace(request.Mode, request.Couple);
            if (why != null) { Time.timeScale = 1; Quit(); }
        }

        void Results(bool paid)
        {
            bool won = outcome.Won || !paid && tracker.Position(racers[0]) == 1;
            Overlay(!outcome.Completed ? (request.Mode == Mode.PoliceChase ? "BUSTED" : "ELIMINATED") : won ? "VICTORY" : "FINISHED", won ? Ui.Gold : Ui.Pink);
            Transform box = overlay.GetChild(0);
            var order = new System.Collections.Generic.List<Racer>(racers);
            order.Sort((a, b) => tracker.Position(a) - tracker.Position(b));
            float y = 170;
            if (request.Mode == Mode.Drift) { Row(box, ref y, "Drift score " + Mathf.RoundToInt(outcome.DriftScore) + " of " + Mathf.RoundToInt(target), Color.white); }
            else if (request.Mode == Mode.TimeTrial) { Row(box, ref y, "Your time " + Time2(outcome.Seconds) + "     target " + Time2(target), Color.white); }
            else if (request.Mode == Mode.PoliceChase) { Row(box, ref y, outcome.Survived ? "You escaped." : "The police stopped you.", Color.white); }
            else
                for (int i = 0; i < order.Count && i < 6; i++)
                {
                    int index = racers.IndexOf(order[i]);
                    Row(box, ref y, (i + 1) + ".   " + order[i].Name + "   " + (order[i].Finished ? Time2(order[i].FinishTime) : order[i].Eliminated ? "out" : "still racing") +
                        (request.Mode == Mode.Championship && index < request.Points.Length ? "     " + request.Points[index] + " pts" : ""), index == 0 ? Ui.Cyan : Color.white);
                }
            if (paid && record != null)
            {
                Row(box, ref y, "Reward: +" + record.coins.ToString("N0") + " coins    +" + record.xp + " XP", Ui.Gold);
                if (outcome.ChampionshipWon) Row(box, ref y, "CHAMPIONSHIP WON", Ui.Gold);
                if (request.Online) Ui.Button(box, "BACK TO ROOM", 330, 730, 440, 100, Ui.Pink, Quit, 40);
                else
                {
                    Ui.Button(box, "CONTINUE", 160, 730, 360, 100, Ui.Pink, Quit, 40);
                    Ui.Button(box, "RACE AGAIN", 580, 730, 360, 100, Ui.Cyan, Restart, 40);
                }
            }
            else
            {
                Ui.Button(box, "NEXT ROUND", 580, 730, 360, 100, Ui.Gold, () => { request.Round++; GameState.Request = request; GameState.Go(GameState.RaceScene); }, 40);
                Ui.Button(box, "LEAVE", 160, 730, 360, 100, Ui.Purple, Quit, 40);
            }
        }

        static void Row(Transform box, ref float y, string text, Color colour)
        {
            Ui.Label(box, text, 60, y, 980, 56, 34, colour, TextAnchor.MiddleCenter);
            y += 66;
        }
    }
}
