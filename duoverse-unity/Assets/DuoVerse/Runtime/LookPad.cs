using UnityEngine;
using UnityEngine.EventSystems;

namespace DuoVerse
{
    public class LookPad : MonoBehaviour, IDragHandler
    {
        public void OnDrag(PointerEventData e) { PlayerInput.LookDelta += e.delta / Screen.height; }
    }
}
