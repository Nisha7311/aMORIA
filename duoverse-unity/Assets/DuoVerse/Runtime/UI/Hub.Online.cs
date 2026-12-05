using DuoVerse.Core.Net;
using DuoVerse.Core.Racing;
using UnityEngine;
using UnityEngine.UI;

namespace DuoVerse
{
    public partial class Hub
    {
        int roomVersion = -1;
        string typed = "";

        /// <summary>Redraws the room screen when the connection or partner changes.</summary>
        void WatchRoom()
        {
            if (current != "Multiplayer") return;
            int v = Online.Room == null ? -1 : Online.Room.Version;
            if (v != roomVersion) Open("Multiplayer");
        }

        void Multiplayer()
        {
            Online room = Online.Room;
            roomVersion = room == null ? -1 : room.Version;
            RectTransform w = Window("Multiplayer");
            if (!Online.Available)
            {
                Line(w, "Online play is not configured in this build.", 50, 130, 1400, 40, Ui.Gold);
                return;
            }
            Line(w, "Two phones, one private room, over the internet. Share the code only with your partner.", 50, 96, 1600, 28, Ui.Faint);
            if (room == null && AmoriaBridge.FromAmoria && AmoriaBridge.Room != null)
            {
                Ui.Button(w, "PLAY WITH " + C.Partner.name.ToUpperInvariant(), 50, 180, 760, 140, Ui.Pink,
                    () => { Online.Open(AmoriaBridge.Room, AmoriaBridge.Hosts); Open("Multiplayer"); }, 44);
                Line(w, "Your shared room from Amoria. Both of you tap this; no code is needed.", 50, 350, 1500, 30, Ui.Faint);
                return;
            }
            if (room == null)
            {
                Ui.Button(w, "CREATE PRIVATE ROOM", 50, 180, 700, 120, Ui.Pink, () => { Online.Open(Realtime.NewCode(), true); Open("Multiplayer"); }, 42);
                Line(w, "Or join your partner's room", 50, 380, 700, 34, Ui.Gold);
                InputField box = CodeBox(w, 50, 450, 460, 100);
                Ui.Button(w, "JOIN", 540, 450, 210, 100, Ui.Cyan, () =>
                {
                    string code = Realtime.CleanCode(box.text);
                    if (code == null) { Say("Enter the 6-character room code"); return; }
                    Online.Open(code, false); Open("Multiplayer");
                }, 40);
                return;
            }
            Line(w, "ROOM CODE", 50, 165, 400, 30, Ui.Faint);
            Ui.Glow(Ui.Label(w, AmoriaBridge.FromAmoria && room.Code == AmoriaBridge.Room ? "SHARED" : room.Code, 50, 200, 700, 130, 112, Color.white), Ui.Pink, 4);
            Line(w, !room.Connected ? "Connecting..." : room.Partner == null ? "Connected. Waiting for your partner..." : "Partner connected", 50, 350, 900, 38,
                room.Partner != null ? Ui.Green : Ui.Cyan);
            if (!room.Connected && room.Problem != null) Line(w, room.Problem, 50, 405, 1600, 22, Ui.Red);
            if (room.Partner != null)
            {
                VehicleSpec v = VehicleCatalog.Find(room.Partner.look.id);
                Line(w, room.Partner.name + "  drives  " + v.Name, 50, 430, 1200, 32, Ui.Pink);
                if (room.Host)
                {
                    Line(w, "Choose for both", 50, 510, 600, 32, Ui.Gold);
                    Mode[] modes = { Mode.Street, Mode.Circuit, Mode.Drag, Mode.OffRoad };
                    for (int i = 0; i < modes.Length; i++)
                    {
                        Mode m = modes[i];
                        Ui.Button(w, Rules.For(m).Title.ToUpperInvariant(), 50 + (i % 2) * 520, 575 + (i / 2) * 110, 500, 90, i % 2 == 0 ? Ui.Cyan : Ui.Purple, () => room.StartRace(m), 32);
                    }
                    Ui.Button(w, "EXPLORE THANJAVUR TOGETHER", 1100, 575, 560, 200, Ui.Pink, () => room.StartWorld(), 32);
                }
                else Line(w, "Your partner (host) chooses the race or Thanjavur.", 50, 520, 1200, 32, Ui.Gold);
            }
            Ui.Button(w, "LEAVE ROOM", 50, 850, 380, 80, Ui.Red, () => { Online.Close(); Open("Multiplayer"); }, 32);
            Line(w, "You are: " + C.Active.name + "   (tap your name card to change)", 470, 868, 1200, 26, Ui.Faint);
        }

        /// <summary>Edits a player's name; it is saved when typing ends.</summary>
        void NameBox(Transform parent, float x, float y, Player who)
        {
            RectTransform r = Ui.Child(parent, "Name", x, y, 560, 80);
            Ui.Panel(r, Ui.Pink, Ui.Deep, 12, 8);
            r.GetComponent<Image>().raycastTarget = true;
            Text words = Ui.Text(r, "", 40, Color.white);
            words.supportRichText = false;
            var input = r.gameObject.AddComponent<InputField>();
            input.textComponent = words;
            input.characterLimit = Career.NameLength;
            input.text = who.name;
            input.onEndEdit.AddListener(s => { if (C.Rename(who, s)) { GameState.Save(); Open("Settings"); } });
        }

        InputField CodeBox(Transform parent, float x, float y, float w, float h)
        {
            RectTransform r = Ui.Child(parent, "Code", x, y, w, h);
            Ui.Panel(r, Ui.Cyan, Ui.Deep, 12, 10);
            r.GetComponent<Image>().raycastTarget = true;
            Text hint = Ui.Text(r, "ROOM CODE", 40, Ui.Faint);
            Text words = Ui.Text(r, "", 62, Color.white);
            words.supportRichText = false;
            var input = r.gameObject.AddComponent<InputField>();
            input.textComponent = words;
            input.placeholder = hint;
            input.characterLimit = Realtime.CodeLength;
            input.text = typed;
            input.onValueChanged.AddListener(s => typed = s.ToUpperInvariant());
            return input;
        }
    }
}
