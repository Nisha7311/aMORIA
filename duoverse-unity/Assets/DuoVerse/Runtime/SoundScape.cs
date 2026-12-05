using UnityEngine;

namespace DuoVerse
{
    /// <summary>Outdoor ambience synthesised in code, so no recordings need a
    /// licence. These are placeholders for recorded regional audio.</summary>
    public class SoundScape : MonoBehaviour
    {
        const int Rate = 22050;

        void Start()
        {
            AudioSource air = gameObject.AddComponent<AudioSource>();
            air.clip = Ambience();
            air.loop = true;
            air.volume = 0.35f;
            air.Play();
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
