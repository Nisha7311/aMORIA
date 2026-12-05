using UnityEngine;

namespace DuoVerse
{
    /// <summary>Builds the world, then places the character and motorcycle on the road.</summary>
    [DefaultExecutionOrder(-100)]
    public class PilotBootstrap : MonoBehaviour
    {
        public WorldBuilder world;
        public Transform character, motorcycle;

        void Awake()
        {
            Application.targetFrameRate = 30;
            Screen.sleepTimeout = SleepTimeout.NeverSleep;
            world.Build();
            Vector3 spawn = new Vector3(world.Pilot.spawn_x, 0.1f, world.Pilot.spawn_z);
            character.position = spawn;
            motorcycle.position = spawn + new Vector3(1.6f, 0.3f, 0);
            Physics.SyncTransforms();
        }
    }
}
