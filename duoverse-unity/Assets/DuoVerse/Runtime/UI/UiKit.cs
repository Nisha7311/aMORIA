using System;
using System.Collections.Generic;
using UnityEngine;
using UnityEngine.EventSystems;
using UnityEngine.UI;

namespace DuoVerse
{
    /// <summary>Neon glass panels, text and icons drawn at run time. All positions are in
    /// the 2000 x 1125 design space of the reference layout.</summary>
    public static class Ui
    {
        public const float W = 2000, H = 1125;

        public static readonly Color Cyan = new Color32(60, 215, 255, 255), Pink = new Color32(255, 62, 200, 255),
            Purple = new Color32(155, 90, 255, 255), Gold = new Color32(255, 190, 70, 255), Red = new Color32(255, 60, 80, 255),
            Green = new Color32(80, 235, 140, 255), Navy = new Color32(14, 20, 48, 225), Deep = new Color32(8, 10, 28, 240),
            Faint = new Color32(165, 180, 215, 255);

        public const string Home = "", Car = "", Flag = "", Map = "", Trophy = "", People = "",
            Target = "", Gift = "", Cart = "", Calendar = "", Mail = "", Gear = "", Wifi = "",
            Heart = "", HeartFull = "", Bolt = "", Coin = "", Gem = "", Lock = "", Plus = "",
            Left = "", Right = "", Globe = "", List = "", Medal = "", Close = "", Star = "",
            Camera = "", Back = "", Pause = "", Person = "", Fire = "", Speed = "";

        static readonly Dictionary<string, Sprite> sprites = new Dictionary<string, Sprite>();

        public static Canvas CreateCanvas(GameObject go)
        {
            Canvas canvas = go.AddComponent<Canvas>();
            canvas.renderMode = RenderMode.ScreenSpaceOverlay;
            CanvasScaler scaler = go.AddComponent<CanvasScaler>();
            scaler.uiScaleMode = CanvasScaler.ScaleMode.ScaleWithScreenSize;
            scaler.referenceResolution = new Vector2(W, H);
            scaler.screenMatchMode = CanvasScaler.ScreenMatchMode.Expand;
            go.AddComponent<GraphicRaycaster>();
            if (Application.isPlaying && UnityEngine.Object.FindFirstObjectByType<EventSystem>() == null)
                new GameObject("EventSystem", typeof(EventSystem), typeof(StandaloneInputModule));
            return canvas;
        }

        /// <summary>A rectangle at design coordinates (from the top left), pinned to the
        /// given screen anchor so wide and narrow phones keep the layout's edges.</summary>
        public static RectTransform Rect(Transform parent, string name, float x, float y, float w, float h, float ax = 0.5f, float ay = 0.5f)
        {
            var r = (RectTransform)new GameObject(name, typeof(RectTransform)).transform;
            r.SetParent(parent, false);
            r.anchorMin = r.anchorMax = new Vector2(ax, ay);
            r.pivot = new Vector2(0, 1);
            r.sizeDelta = new Vector2(w, h);
            r.anchoredPosition = new Vector2(x - ax * W, -(y - (1 - ay) * H));
            return r;
        }

        /// <summary>A child placed from the parent's top left corner.</summary>
        public static RectTransform Child(Transform parent, string name, float x, float y, float w, float h)
        {
            var r = (RectTransform)new GameObject(name, typeof(RectTransform)).transform;
            r.SetParent(parent, false);
            r.anchorMin = r.anchorMax = r.pivot = new Vector2(0, 1);
            r.sizeDelta = new Vector2(w, h);
            r.anchoredPosition = new Vector2(x, -y);
            return r;
        }

        public static RectTransform Fill(Transform parent, string name, Color color, bool blocks)
        {
            var r = (RectTransform)new GameObject(name, typeof(RectTransform), typeof(Image)).transform;
            r.SetParent(parent, false);
            r.anchorMin = Vector2.zero; r.anchorMax = Vector2.one; r.offsetMin = r.offsetMax = Vector2.zero;
            Image i = r.GetComponent<Image>();
            i.color = color; i.raycastTarget = blocks;
            return r;
        }

        public static Image Solid(RectTransform r, Color color, bool blocks = false)
        {
            Image i = r.gameObject.AddComponent<Image>();
            i.color = color; i.raycastTarget = blocks;
            return i;
        }

        /// <summary>Slanted glass panel with a glowing border.</summary>
        public static RectTransform Panel(RectTransform r, Color border, Color fill, float skew = 14, float glow = 12)
        {
            Image holder = r.gameObject.AddComponent<Image>();
            holder.color = new Color(0, 0, 0, 0);
            var art = Child(r, "Art", -glow, -glow, r.sizeDelta.x + glow * 2, r.sizeDelta.y + glow * 2);
            Image i = art.gameObject.AddComponent<Image>();
            i.sprite = PanelSprite((int)r.sizeDelta.x, (int)r.sizeDelta.y, skew, glow, border, fill);
            i.raycastTarget = false;
            art.SetAsFirstSibling();
            return r;
        }

        static Sprite PanelSprite(int w, int h, float skew, float glow, Color border, Color fill)
        {
            string key = w + "x" + h + "/" + skew + "/" + glow + ColorUtility.ToHtmlStringRGBA(border) + ColorUtility.ToHtmlStringRGBA(fill);
            Sprite s;
            if (sprites.TryGetValue(key, out s) && s != null) return s;
            const float scale = 0.5f;
            int tw = Mathf.Max(4, Mathf.CeilToInt((w + glow * 2) * scale)), th = Mathf.Max(4, Mathf.CeilToInt((h + glow * 2) * scale));
            float cut = Mathf.Min(12, h * 0.2f);
            Vector2[] p =
            {
                new Vector2(skew + cut, 0), new Vector2(w - cut * 0.3f, 0), new Vector2(w, cut * 0.6f), new Vector2(w - skew, h - cut),
                new Vector2(w - skew - cut, h), new Vector2(cut * 0.3f, h), new Vector2(0, h - cut * 0.6f), new Vector2(skew, cut)
            };
            var pixels = new Color32[tw * th];
            for (int y = 0; y < th; y++)
                for (int x = 0; x < tw; x++)
                {
                    Vector2 q = new Vector2((x + 0.5f) / scale - glow, h - ((y + 0.5f) / scale - glow));
                    float d = Distance(p, q);
                    Color c;
                    if (d <= 0)
                    {
                        float v = Mathf.Clamp01(q.y / h);
                        c = Color.Lerp(Color.Lerp(fill, border, 0.2f), fill, Mathf.Sqrt(v));
                        c.a = fill.a;
                        float inner = Mathf.Clamp01(1 + d / 16f);
                        c = Color.Lerp(c, new Color(border.r, border.g, border.b, 1), inner * inner * 0.5f);
                        if (d > -3.2f) c = Color.Lerp(border, Color.white, 0.25f);
                    }
                    else
                    {
                        float fade = glow <= 0 ? 0 : Mathf.Clamp01(1 - d / glow);
                        c = border; c.a = fade * fade * 0.75f * border.a;
                        if (d < 1.2f) c.a = border.a;
                    }
                    pixels[y * tw + x] = c;
                }
            var t = new Texture2D(tw, th, TextureFormat.RGBA32, false) { wrapMode = TextureWrapMode.Clamp };
            t.SetPixels32(pixels);
            t.Apply(false, true);
            s = Sprite.Create(t, new UnityEngine.Rect(0, 0, tw, th), new Vector2(0.5f, 0.5f), 100);
            sprites[key] = s;
            return s;
        }

        static float Distance(Vector2[] p, Vector2 q)
        {
            float best = float.MaxValue;
            bool inside = false;
            for (int i = 0, j = p.Length - 1; i < p.Length; j = i++)
            {
                Vector2 e = p[j] - p[i], w = q - p[i];
                Vector2 b = w - e * Mathf.Clamp01(Vector2.Dot(w, e) / e.sqrMagnitude);
                best = Mathf.Min(best, b.sqrMagnitude);
                if ((p[i].y > q.y) != (p[j].y > q.y) && q.x < (p[j].x - p[i].x) * (q.y - p[i].y) / (p[j].y - p[i].y) + p[i].x) inside = !inside;
            }
            return Mathf.Sqrt(best) * (inside ? -1 : 1);
        }

        public static Text Text(Transform parent, string value, float size, Color color, TextAnchor align = TextAnchor.MiddleCenter, bool italic = false)
        {
            var r = (RectTransform)new GameObject("Text", typeof(RectTransform), typeof(Text)).transform;
            r.SetParent(parent, false);
            r.anchorMin = Vector2.zero; r.anchorMax = Vector2.one; r.offsetMin = r.offsetMax = Vector2.zero;
            Text t = r.GetComponent<Text>();
            t.font = Kit.Get.font; t.text = value; t.fontSize = Mathf.RoundToInt(size); t.color = color; t.alignment = align;
            t.fontStyle = italic ? FontStyle.Italic : FontStyle.Normal;
            t.raycastTarget = false;
            t.horizontalOverflow = HorizontalWrapMode.Wrap; t.verticalOverflow = VerticalWrapMode.Overflow;
            return t;
        }

        public static Text Label(Transform parent, string value, float x, float y, float w, float h, float size, Color color, TextAnchor align = TextAnchor.MiddleLeft)
        {
            return Text(Child(parent, "Label", x, y, w, h), value, size, color, align);
        }

        public static Text Icon(Transform parent, string code, float x, float y, float size, Color color)
        {
            Text t = Text(Child(parent, "Icon", x, y, size * 1.25f, size * 1.25f), code, size, color);
            t.font = Kit.Get.icons;
            t.horizontalOverflow = HorizontalWrapMode.Overflow;
            return t;
        }

        public static void Glow(Text t, Color color, float spread = 2.5f)
        {
            var o = t.gameObject.AddComponent<Outline>();
            o.effectColor = new Color(color.r, color.g, color.b, 0.55f);
            o.effectDistance = new Vector2(spread, -spread);
        }

        public static void Bar(Transform parent, float x, float y, float w, float h, float fraction, Color color)
        {
            Solid(Child(parent, "Track", x, y, w, h), new Color(0, 0, 0, 0.55f));
            if (fraction > 0.001f) Solid(Child(parent, "Level", x, y, w * Mathf.Clamp01(fraction), h), color);
        }

        public static RectTransform Press(RectTransform r, Action action)
        {
            Image i = r.GetComponent<Image>();
            if (i == null) i = Solid(r, new Color(0, 0, 0, 0));
            i.raycastTarget = true;
            r.gameObject.AddComponent<PressFx>().action = action;
            return r;
        }

        public static RectTransform Button(Transform parent, string label, float x, float y, float w, float h, Color color, Action action, float size = 34)
        {
            RectTransform r = Child(parent, label, x, y, w, h);
            Panel(r, color, Color.Lerp(Deep, color, 0.28f), 16, 10);
            Glow(Text(r, label, size, Color.white, TextAnchor.MiddleCenter, true), color, 1.5f);
            return Press(r, action);
        }
    }

    /// <summary>Tap with a small press animation; hold callbacks for driving controls.</summary>
    public class PressFx : MonoBehaviour, IPointerDownHandler, IPointerUpHandler, IPointerClickHandler, IPointerEnterHandler, IPointerExitHandler
    {
        public Action action, down, up;
        float target = 1f;

        public void OnPointerDown(PointerEventData e) { target = 0.94f; if (down != null) down(); }
        public void OnPointerUp(PointerEventData e) { target = 1f; if (up != null) up(); }
        public void OnPointerClick(PointerEventData e) { if (action != null) action(); }
        public void OnPointerEnter(PointerEventData e) { target = 1.025f; }
        public void OnPointerExit(PointerEventData e) { target = 1f; }
        void OnDisable() { if (up != null) up(); }

        void Update()
        {
            float s = Mathf.Lerp(transform.localScale.x, target, 1 - Mathf.Exp(-18 * Time.unscaledDeltaTime));
            transform.localScale = new Vector3(s, s, 1);
        }
    }

    /// <summary>Slides and fades a screen in when it opens.</summary>
    public class Appear : MonoBehaviour
    {
        CanvasGroup group;
        float t;
        Vector2 rest;

        void Start()
        {
            group = gameObject.AddComponent<CanvasGroup>();
            rest = ((RectTransform)transform).anchoredPosition;
        }

        void Update()
        {
            if (t >= 1) return;
            t = Mathf.Min(1, t + Time.unscaledDeltaTime * 4.5f);
            float e = 1 - (1 - t) * (1 - t);
            group.alpha = e;
            ((RectTransform)transform).anchoredPosition = rest + new Vector2(40 * (1 - e), 0);
        }
    }

    /// <summary>Drag to turn the showroom camera, wheel or two fingers to zoom.</summary>
    public class DragArea : MonoBehaviour, IDragHandler, IScrollHandler
    {
        public Action<Vector2> dragged;
        public Action<float> zoomed;
        float pinch;

        public void OnDrag(PointerEventData e) { if (Input.touchCount < 2 && dragged != null) dragged(e.delta / Screen.height); }
        public void OnScroll(PointerEventData e) { if (zoomed != null) zoomed(-e.scrollDelta.y * 0.08f); }

        void Update()
        {
            if (Input.touchCount != 2 || zoomed == null) { pinch = 0; return; }
            float d = Vector2.Distance(Input.GetTouch(0).position, Input.GetTouch(1).position) / Screen.height;
            if (pinch > 0) zoomed((pinch - d) * 2f);
            pinch = d;
        }
    }
}
