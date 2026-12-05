using UnityEngine;
using UnityEngine.EventSystems;
using UnityEngine.UI;

namespace DuoVerse
{
    /// <summary>Creates the on-screen stick, look area and buttons at run time.
    /// Needs Active Input Handling to include the old Input Manager.</summary>
    public class TouchControls : MonoBehaviour
    {
        void Awake()
        {
            Canvas canvas = gameObject.AddComponent<Canvas>();
            canvas.renderMode = RenderMode.ScreenSpaceOverlay;
            CanvasScaler scaler = gameObject.AddComponent<CanvasScaler>();
            scaler.uiScaleMode = CanvasScaler.ScaleMode.ScaleWithScreenSize;
            scaler.referenceResolution = new Vector2(1920, 1080);
            scaler.matchWidthOrHeight = 1f;
            gameObject.AddComponent<GraphicRaycaster>();
            if (FindFirstObjectByType<EventSystem>() == null)
                new GameObject("EventSystem", typeof(EventSystem), typeof(StandaloneInputModule));

            RectTransform look = Area("Look", new Vector2(0.5f, 0), Vector2.one, new Color(0, 0, 0, 0));
            look.gameObject.AddComponent<LookPad>();
            RectTransform pad = Box("Stick", Vector2.zero, new Vector2(260, 260), 360, new Color(1, 1, 1, 0.15f));
            RectTransform knob = Box("Knob", new Vector2(0.5f, 0.5f), Vector2.zero, 130, new Color(1, 1, 1, 0.45f));
            knob.SetParent(pad, false);
            knob.GetComponent<Image>().raycastTarget = false;
            pad.gameObject.AddComponent<Stick>().knob = knob;

            Button("USE", new Vector2(-190, 420)).onDown = PlayerInput.PressUse;
            Button("JUMP", new Vector2(-190, 200)).onDown = PlayerInput.PressJump;
            Button("CROUCH", new Vector2(-420, 420)).onDown = PlayerInput.PressCrouch;
            RectTransform clock = Box("TIME", Vector2.one, new Vector2(-130, -110), 150, new Color(0, 0, 0, 0.3f));
            Label(clock, "TIME", 32);
            clock.gameObject.AddComponent<HoldButton>().onDown = PlayerInput.PressTime;
            HoldButton brake = Button("BRAKE", new Vector2(-420, 200));
            brake.onDown = () => PlayerInput.Brake = true;
            brake.onUp = () => PlayerInput.Brake = false;

            Text credit = Label(transform, "Map data © OpenStreetMap contributors (ODbL)  |  Elevation: Copernicus DEM", 22);
            RectTransform rt = credit.rectTransform;
            rt.anchorMin = rt.anchorMax = new Vector2(0.5f, 0);
            rt.offsetMin = rt.offsetMax = Vector2.zero;
            rt.sizeDelta = new Vector2(1100, 40);
            rt.anchoredPosition = new Vector2(0, 24);
        }

        void OnDisable() { PlayerInput.Reset(); }

        RectTransform Area(string name, Vector2 min, Vector2 max, Color color)
        {
            GameObject go = new GameObject(name, typeof(RectTransform), typeof(Image));
            go.transform.SetParent(transform, false);
            RectTransform r = (RectTransform)go.transform;
            r.anchorMin = min; r.anchorMax = max; r.offsetMin = r.offsetMax = Vector2.zero;
            go.GetComponent<Image>().color = color;
            return r;
        }

        RectTransform Box(string name, Vector2 anchor, Vector2 position, float size, Color color)
        {
            RectTransform r = Area(name, anchor, anchor, color);
            r.sizeDelta = new Vector2(size, size);
            r.anchoredPosition = position;
            return r;
        }

        HoldButton Button(string text, Vector2 position)
        {
            RectTransform r = Box(text, new Vector2(1, 0), position, 180, new Color(0, 0, 0, 0.35f));
            Label(r, text, 36);
            return r.gameObject.AddComponent<HoldButton>();
        }

        static Text Label(Transform parent, string text, int size)
        {
            GameObject go = new GameObject("Label", typeof(RectTransform), typeof(Text));
            go.transform.SetParent(parent, false);
            Text t = go.GetComponent<Text>();
            t.text = text; t.fontSize = size; t.alignment = TextAnchor.MiddleCenter; t.raycastTarget = false;
            t.font = Resources.GetBuiltinResource<Font>("LegacyRuntime.ttf");
            RectTransform r = t.rectTransform;
            r.anchorMin = Vector2.zero; r.anchorMax = Vector2.one; r.offsetMin = r.offsetMax = Vector2.zero;
            return t;
        }
    }
}
