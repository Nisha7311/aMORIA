using UnityEngine;

namespace DuoVerse
{
    /// <summary>Engine and outdoor ambience synthesised in code, so no recordings need a
    /// licence. These are placeholders for recorded regional audio.</summary>
    public class SoundScape : MonoBehaviour
    {
        public MotorcycleController motorcycle;

        const int Rate = 22050;
        AudioSource engine, air;

        void Start()
        {
            engine = motorcycle.gameObject.AddComponent<AudioSource>();
            engine.clip = Engine();
            engine.loop = true;
            engine.spatialBlend = 0.7f;
            engine.volume = 0;
            engine.Play();

            air = gameObject.AddComponent<AudioSource>();
            air.clip = Ambience();
            air.loop = true;
            air.volume = 0.35f;
            air.Play();
        }

        void Update()
        {
            float speed = motorcycle.GetComponent<Rigidbody>().linearVelocity.magnitude;
            float throttle = motorcycle.Ridden ? Mathf.Abs(PlayerInput.Stick.y) : 0;
            engine.volume = Mathf.MoveTowards(engine.volume, motorcycle.Ridden ? 0.35f + 0.3f * throttle : 0, Time.deltaTime * 2);
            // Four simple gears: pitch climbs within each and drops at the change.
            float gear = Mathf.Min(Mathf.Floor(speed / 6f), 3);
            float within = Mathf.Clamp01((speed - gear * 6f) / 6f);
            engine.pitch = Mathf.Lerp(engine.pitch, 0.8f + within * 0.9f + gear * 0.12f + throttle * 0.15f, Time.deltaTime * 8);
        }

        static AudioClip Engine()
        {
            float[] d = new float[Rate];
            var random = new System.Random(7);
            float smooth = 0;
            for (int i = 0; i < d.Length; i++)
            {
                float t = (float)i / Rate;
                float fire = Mathf.Repeat(t * 28f, 1f);
                float thump = Mathf.Exp(-fire * 7f);
                smooth += ((float)random.NextDouble() * 2 - 1 - smooth) * 0.25f;
                d[i] = thump * (0.45f * Mathf.Sin(2 * Mathf.PI * 84f * t) + 0.7f * smooth) + 0.1f * Mathf.Sin(2 * Mathf.PI * 56f * t);
            }
            return Clip("Engine", d);
        }

        static AudioClip Ambience()
        {
            float[] d = new float[Rate * 12];
            var random = new System.Random(11);
            float wind = 0;
            for (int i = 0; i < d.Length; i++)
            {
                wind += ((float)random.NextDouble() * 2 - 1 - wind) * 0.02f;
                d[i] = wind * 0.35f;
            }
            for (int call = 0; call < 14; call++)
            {
                int start = random.Next(Rate / 2, d.Length - Rate);
                float pitch = 2200f + (float)random.NextDouble() * 2200f;
                int chirps = 1 + random.Next(4);
                for (int c = 0; c < chirps; c++)
                {
                    int length = Rate / 14;
                    float angle = 0;
                    for (int i = 0; i < length; i++)
                    {
                        float u = (float)i / length;
                        angle += 2 * Mathf.PI * pitch * (1 + 0.25f * Mathf.Sin(u * Mathf.PI * 2)) / Rate;
                        d[start + c * Rate / 9 + i] += Mathf.Sin(angle) * Mathf.Sin(u * Mathf.PI) * 0.09f;
                    }
                }
            }
            return Clip("Ambience", d);
        }

        static AudioClip Clip(string name, float[] data)
        {
            AudioClip c = AudioClip.Create(name, data.Length, 1, Rate, false);
            c.SetData(data, 0);
            return c;
        }
    }
}
