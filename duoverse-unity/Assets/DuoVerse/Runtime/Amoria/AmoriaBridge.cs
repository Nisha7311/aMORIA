using DuoVerse.Core.Racing;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>What Amoria hands the game when it opens it: the two display names, which
    /// of the pair this phone is, and the couple's shared room. No password, token or
    /// account identifier is passed.</summary>
    public static class AmoriaBridge
    {
        static bool read;
        static string me, partner, room;
        static int slot;

        public static bool FromAmoria { get { Read(); return me != null; } }

        public static string Room { get { Read(); return room; } }

        /// <summary>The first of the pair hosts the shared room.</summary>
        public static bool Hosts { get { Read(); return slot == 1; } }

        static void Read()
        {
            if (read || !Application.isPlaying) return;
            read = true;
#if UNITY_ANDROID && !UNITY_EDITOR
            using (var player = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
            using (var activity = player.GetStatic<AndroidJavaObject>("currentActivity"))
            using (var intent = activity.Call<AndroidJavaObject>("getIntent"))
            {
                me = Career.CleanName(intent.Call<string>("getStringExtra", "amoria.me"));
                partner = Career.CleanName(intent.Call<string>("getStringExtra", "amoria.partner"));
                room = Core.Net.Realtime.CleanCode(intent.Call<string>("getStringExtra", "amoria.room"));
                slot = intent.Call<int>("getIntExtra", "amoria.slot", 1);
            }
#endif
        }

        /// <summary>Uses Amoria's names and gives each partner their own driver slot.</summary>
        public static void Apply(Career career)
        {
            if (!FromAmoria) return;
            career.Data.queenActive = slot == 2;
            career.Rename(career.Active, me);
            career.Rename(career.Partner, partner);
        }

        /// <summary>Saves and ends the game. It runs in its own process inside Amoria, so
        /// Android returns to the screen that opened it with the session untouched.</summary>
        public static void Exit()
        {
            GameState.Save();
            Online.Close();
            Application.Quit();
        }
    }
}
