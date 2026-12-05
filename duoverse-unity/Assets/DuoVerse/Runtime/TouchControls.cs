using UnityEngine;
using UnityEngine.UI;

namespace DuoVerse
{
    /// <summary>Open-world controls: a stick and look area on foot, driving pads in a
    /// vehicle.</summary>
    public class TouchControls : MonoBehaviour
    {
        public RideInteraction ride;

        GameObject foot, drive;

        void Awake()
        {
            Ui.CreateCanvas(gameObject);
            foot = Group("On foot");
            drive = Group("Driving");

            RectTransform look = Ui.Fill(foot.transform, "Look", new Color(0, 0, 0, 0), true);
            look.anchorMin = new Vector2(0.5f, 0);
            look.gameObject.AddComponent<LookPad>();
            RectTransform pad = Ui.Rect(foot.transform, "Stick", 70, 735, 320, 320, 0, 0);
            Ui.Panel(pad, Ui.Cyan, new Color(0.05f, 0.1f, 0.25f, 0.45f), 0, 14);
            pad.GetComponent<Image>().raycastTarget = true;
            RectTransform knob = Ui.Child(pad, "Knob", 0, 0, 130, 130);
            knob.anchorMin = knob.anchorMax = knob.pivot = new Vector2(0.5f, 0.5f);
            knob.anchoredPosition = Vector2.zero;
            Ui.Solid(knob, new Color(0.4f, 0.85f, 1f, 0.6f));
            // The stick measures from the centre of its own rectangle.
            pad.gameObject.AddComponent<Stick>().knob = knob;
            Tap(foot.transform, "USE", 1765, 660, Ui.Pink, PlayerInput.PressUse);
            Tap(foot.transform, "JUMP", 1765, 885, Ui.Cyan, PlayerInput.PressJump);
            Tap(foot.transform, "CROUCH", 1530, 885, Ui.Purple, PlayerInput.PressCrouch);

            DriveControls.Reset();
            DriveControls.Wheel(drive.transform);
            Small(drive.transform, "EXIT", 1480, PlayerInput.PressUse);
            Small(drive.transform, "CAM", 1320, () => ride.NextCamera());
            Small(transform, "HOME", 1810, () => ride.Leave());
            Small(transform, "TIME", 1650, PlayerInput.PressTime);

            Text credit = Ui.Text(Ui.Rect(transform, "Credit", 500, 6, 1000, 30, 0.5f, 1), "Map data © OpenStreetMap contributors (ODbL)  |  Elevation: Copernicus DEM", 20, Color.white);
            Ui.Glow(credit, Color.black, 1.5f);
            drive.SetActive(false);
        }

        GameObject Group(string name)
        {
            return Ui.Fill(transform, name, new Color(0, 0, 0, 0), false).gameObject;
        }

        static void Tap(Transform parent, string label, float x, float y, Color colour, System.Action action)
        {
            RectTransform r = Ui.Rect(parent, label, x, y, 200, 180, 1, 0);
            Ui.Panel(r, colour, new Color(colour.r * 0.2f, colour.g * 0.2f, colour.b * 0.35f, 0.6f), 22, 14);
            Ui.Glow(Ui.Text(r, label, 40, Color.white, TextAnchor.MiddleCenter, true), colour);
            Ui.Press(r, null);
            r.GetComponent<PressFx>().down = action;
        }

        static void Small(Transform parent, string label, float x, System.Action action)
        {
            RectTransform holder = Ui.Rect(parent, label, x, 40, 140, 74, 1, 1);
            Ui.Button(holder, label, 0, 0, 140, 74, Ui.Purple, action, 28);
        }

        public void Driving(bool value)
        {
            DriveControls.Reset();
            PlayerInput.Reset();
            drive.SetActive(value);
            foot.SetActive(!value);
        }

        void Update()
        {
            if (Input.GetKeyDown(KeyCode.Escape)) ride.Leave();
        }

        void OnDisable() { PlayerInput.Reset(); }
    }
}
