using UnityEngine;
using UnityEngine.EventSystems;

namespace DuoVerse
{
    public class Stick : MonoBehaviour, IPointerDownHandler, IDragHandler, IPointerUpHandler
    {
        public RectTransform knob;

        public void OnPointerDown(PointerEventData e) { OnDrag(e); }

        public void OnDrag(PointerEventData e)
        {
            RectTransform r = (RectTransform)transform;
            Vector2 local;
            if (!RectTransformUtility.ScreenPointToLocalPointInRectangle(r, e.position, e.pressEventCamera, out local)) return;
            Vector2 v = Vector2.ClampMagnitude((local - r.rect.center) / (r.rect.width * 0.4f), 1f);
            PlayerInput.Stick = v;
            knob.anchoredPosition = v * r.rect.width * 0.3f;
        }

        public void OnPointerUp(PointerEventData e)
        {
            PlayerInput.Stick = Vector2.zero;
            knob.anchoredPosition = Vector2.zero;
        }
    }
}
