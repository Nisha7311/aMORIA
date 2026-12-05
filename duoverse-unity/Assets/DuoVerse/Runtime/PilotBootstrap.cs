using DuoVerse.Core.Racing;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>Builds the world, then places the walker and the selected vehicle on the
    /// road.</summary>
    [DefaultExecutionOrder(-100)]
    public class PilotBootstrap : MonoBehaviour
    {
        public WorldBuilder world;
        public Transform character;
        public Vegetation vegetation;
        public RideInteraction ride;

        void Awake()
        {
            GameState.Apply();
            world.Build();
            if (vegetation != null) vegetation.Build();
            float x = world.Pilot.spawn_x, z = world.Pilot.spawn_z;
            character.position = new Vector3(x, world.Terrain.Sample(x, z) + 0.15f, z);
            Career career = GameState.Career;
            VehicleSpec spec = VehicleCatalog.Find(career.Active.selected);
            ride.bike = CarController.Create(spec, career.Find(spec.Id), new Vector3(x - 2.6f, world.Terrain.Sample(x - 2.6f, z) + 0.3f, z + 0.5f), Quaternion.Euler(0, -90, 0));
            ride.bike.locked = true;
            AudioListener.volume = GameState.Effects;
            if (Online.Room != null) gameObject.AddComponent<OnlineWorld>().ride = ride;
            Physics.SyncTransforms();
        }
    }
}
