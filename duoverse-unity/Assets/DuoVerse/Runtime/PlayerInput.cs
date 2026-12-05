using UnityEngine;

namespace DuoVerse
{
    /// <summary>Values set by the touch controls and read by the character and vehicle.</summary>
    public static class PlayerInput
    {
        public static Vector2 Stick;
        public static Vector2 LookDelta;
        public static bool Brake;
        static bool jumpQueued, useQueued, crouchQueued, timeQueued;

        public static void PressJump() { jumpQueued = true; }
        public static void PressUse() { useQueued = true; }
        public static bool TakeJump() { bool v = jumpQueued; jumpQueued = false; return v; }
        public static void PressCrouch() { crouchQueued = true; }
        public static bool TakeCrouch() { bool v = crouchQueued; crouchQueued = false; return v; }
        public static void PressTime() { timeQueued = true; }
        public static bool TakeTime() { bool v = timeQueued; timeQueued = false; return v; }
        public static bool TakeUse() { bool v = useQueued; useQueued = false; return v; }
        public static void Reset() { Stick = LookDelta = Vector2.zero; Brake = jumpQueued = useQueued = crouchQueued = timeQueued = false; }
    }
}
