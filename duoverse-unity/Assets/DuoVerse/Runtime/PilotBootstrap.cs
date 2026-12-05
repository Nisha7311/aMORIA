using UnityEngine;

namespace DuoVerse
{
    /// <summary>Builds the world, then places the character and motorcycle on the road.</summary>
    [DefaultExecutionOrder(-100)]
    public class PilotBootstrap : MonoBehaviour
    {
        public WorldBuilder world;
        public Transform character, motorcycle;
        public Vegetation vegetation;

        void Awake()
        {
            Application.targetFrameRate = 30;
            Screen.sleepTimeout = SleepTimeout.NeverSleep;
            // Very dense screens render at 900 lines to protect frame rate and heat.
            if (Screen.height > 900) Screen.SetResolution(Screen.width * 900 / Screen.height, 900, true);
            world.Build();
            if (vegetation != null) vegetation.Build();
            float x = world.Pilot.spawn_x, z = world.Pilot.spawn_z;
            Vector3 spawn = new Vector3(x, world.Terrain.Sample(x, z) + 0.15f, z);
            character.position = spawn;
            motorcycle.position = new Vector3(x + 1.6f, world.Terrain.Sample(x + 1.6f, z) + 0.2f, z);
            Physics.SyncTransforms();
        }
    }
}
