// Pure C# (C# 5 syntax, no UnityEngine) so it can be tested without a Unity Editor.
using System;
using System.Collections.Generic;

namespace DuoVerse.Core.Racing
{
    public enum Category
    {
        NormalBike, SportsBike, Superbike, HyperBike, Hatchback, Sedan, SportsCar, Muscle, Supercar, Hypercar,
        Luxury, Suv, Jeep, Rally, Formula, MonsterTruck, OffRoad, ElectricSuper, Concept, Special
    }

    public enum Rarity { Common, Uncommon, Rare, Epic, Legendary, Royal }

    /// <summary>Dimensions in metres from which the game builds a vehicle's own body.</summary>
    public class BodyShape
    {
        public int Wheels;
        public float Length, Width, Height, WheelRadius, Ride, Nose, CabinStart, CabinLength, CabinHeight, Wing, Taper;
        public bool OpenWheels, OpenTop, Bike;
        public uint Paint;
    }

    /// <summary>Parameters of the synthesised engine note.</summary>
    public class EngineVoice
    {
        public bool Electric;
        public int Cylinders;
        public float IdleHz, Rasp, Whine;
    }

    public class VehicleSpec
    {
        public string Id, Name;
        public Category Category;
        public Rarity Rarity;
        public int Speed, Acceleration, Handling, Braking, Nitro;
        public int UnlockLevel, Price, Trophies, Tokens;
        public BodyShape Body;
        public EngineVoice Engine;

        public bool IsBike { get { return Body.Bike; } }
    }

    /// <summary>All vehicles are fictional. Every entry has its own proportions, colour,
    /// statistics and engine note, derived deterministically from its identity.</summary>
    public static class VehicleCatalog
    {
        public const string Starter = "bike-nila-100";
        public const string KingRide = "special-king-nisha";
        public const string QueenRide = "special-queen-ranjith";

        class Family
        {
            public Category Category; public string Prefix; public int Level;
            public int[] Stats; public float[] Shape; public int Cylinders; public float Idle; public string[] Names;
        }

        // Shape: length, width, height, wheel radius, ride height, nose, cabin start, cabin length, cabin height, wing, taper
        static readonly Family[] Families =
        {
            F(Category.NormalBike, "bike", 1, S(22,24,45,30,15), B(1.95f,0.7f,0.62f,0.31f,0.2f,0.2f,0,0,0,0,0.1f), 1, 28, "Nila 100","Mullai 110","Kaveri 125","Vaigai 135","Palar 150"),
            F(Category.SportsBike, "sbike", 5, S(45,50,60,46,35), B(2.0f,0.72f,0.7f,0.32f,0.18f,0.3f,0,0,0,0.05f,0.2f), 2, 38, "Puyal 200","Minnal 250","Soorai 300","Alai 350","Thendral RS"),
            F(Category.Superbike, "superbike", 14, S(68,74,70,66,55), B(2.05f,0.74f,0.72f,0.33f,0.16f,0.36f,0,0,0,0.08f,0.25f), 4, 46, "Garuda 600","Vel 750","Sooriyan 900","Idi 1000","Agni R"),
            F(Category.HyperBike, "hyperbike", 18, S(82,88,72,74,70), B(2.15f,0.78f,0.7f,0.34f,0.15f,0.42f,0,0,0,0.12f,0.3f), 4, 52, "Vajra X","Kaala Zero","Sudar H2","Mazhai Blade","Yali Apex"),
            F(Category.Hatchback, "hatch", 3, S(30,30,48,40,20), B(3.7f,1.66f,0.62f,0.31f,0.2f,0.75f,0.9f,2.2f,0.62f,0,0.12f), 3, 30, "Kuruvi","Chittu GT","Sparrow One","Marina Hop","Kovai Dash"),
            F(Category.Sedan, "sedan", 6, S(40,36,52,50,25), B(4.6f,1.8f,0.62f,0.33f,0.18f,1.15f,1.4f,2.1f,0.56f,0,0.12f), 4, 30, "Madurai Classic","Delta LX","Anna Cruiser","Coromandel","Nilgiri S"),
            F(Category.SportsCar, "sports", 8, S(58,56,66,60,42), B(4.35f,1.85f,0.56f,0.34f,0.14f,1.4f,1.7f,1.55f,0.46f,0.12f,0.22f), 6, 38, "Veera GT","Kadal Coupe","Pallava RS","Chola Sprint","Pandya S"),
            F(Category.Muscle, "muscle", 12, S(66,68,44,48,50), B(4.95f,1.96f,0.68f,0.37f,0.17f,1.9f,2.15f,1.65f,0.46f,0.1f,0.08f), 8, 24, "Kaalai 440","Thunder Bull","Aiyanar V8","Salem Stampede","Karuppu SS"),
            F(Category.Supercar, "super", 15, S(78,78,76,76,64), B(4.5f,2.0f,0.5f,0.35f,0.11f,1.25f,1.45f,1.55f,0.42f,0.2f,0.34f), 8, 42, "Silambam","Vaanam V10","Siruthai","Peregrine S","Rajali"),
            F(Category.Hypercar, "hyper", 20, S(90,90,82,84,78), B(4.7f,2.06f,0.48f,0.36f,0.1f,1.3f,1.5f,1.6f,0.4f,0.3f,0.4f), 12, 48, "Brahma W16","Nakshatra","Veyil One","Maya Zenith","Ananta"),
            F(Category.Luxury, "luxury", 17, S(64,52,58,68,40), B(5.4f,1.98f,0.74f,0.38f,0.18f,1.6f,1.9f,2.55f,0.62f,0,0.08f), 12, 28, "Maharaja","Rani Royale","Palace Phantom","Chettinad Grand","Durbar L"),
            F(Category.Suv, "suv", 10, S(46,40,46,48,28), B(4.7f,1.96f,0.85f,0.39f,0.28f,1.1f,1.35f,2.9f,0.72f,0,0.06f), 6, 28, "Yercaud","Kodai Trail","Valparai XL","Meghamalai","Sirumalai"),
            F(Category.Jeep, "jeep", 9, S(34,38,50,40,24), B(3.9f,1.86f,0.78f,0.41f,0.34f,1.2f,1.45f,1.7f,0.74f,0,0.02f), 4, 26, "Kattu Raja","Estate 4x4","Forest Ranger","Hill Mule","Vetta"),
            F(Category.Rally, "rally", 13, S(62,70,80,62,56), B(4.15f,1.88f,0.64f,0.34f,0.23f,1.0f,1.2f,2.1f,0.56f,0.32f,0.14f), 4, 40, "Gravel Fox","Puzhuthi Evo","Ghat Hunter","Dust Devil","Kurinji R"),
            F(Category.Formula, "formula", 30, S(94,92,96,94,70), B(5.3f,2.0f,0.34f,0.36f,0.07f,2.1f,2.55f,0.8f,0.28f,0.55f,0.62f), 6, 62, "Apex F1","Chakra GP","Velocity Open","Sprint Arrow","Grid King"),
            F(Category.MonsterTruck, "monster", 25, S(55,58,40,50,60), B(5.2f,3.0f,1.1f,0.86f,1.05f,1.5f,1.75f,2.0f,0.8f,0.1f,0.06f), 8, 21, "Yaanai","Boulder Beast","Mammoth 66","Quake","Periya Karadi"),
            F(Category.OffRoad, "offroad", 11, S(44,52,58,46,38), B(4.2f,2.05f,0.62f,0.47f,0.42f,1.1f,1.35f,1.6f,0.7f,0.15f,0.15f), 4, 34, "Dune Rider","Mudskipper","Sand Cat","Ravine","Thar Hopper"),
            F(Category.ElectricSuper, "electric", 22, S(86,96,84,82,74), B(4.65f,2.02f,0.52f,0.36f,0.11f,1.2f,1.4f,1.85f,0.42f,0.14f,0.36f), 0, 90, "Volt Arasu","Ion Mayil","Photon E","Silent Storm","Current X"),
            F(Category.Concept, "concept", 40, S(97,97,92,92,94), B(4.8f,2.12f,0.46f,0.38f,0.09f,1.5f,1.6f,2.0f,0.36f,0.42f,0.55f), 0, 110, "Vimana Zero","Cosmo Yazhi","Neon Peacock","Event Horizon","Kalki 2100"),
            F(Category.Special, "special", 35, S(88,86,88,86,86), B(4.6f,2.02f,0.52f,0.37f,0.12f,1.3f,1.5f,1.7f,0.43f,0.35f,0.38f), 10, 44, "Festival Ther","Pongal Gold","Deepavali Spark","Couple Eternity","Heritage 1010")
        };

        static Family F(Category c, string prefix, int level, int[] stats, float[] shape, int cylinders, float idle, params string[] names)
        {
            return new Family { Category = c, Prefix = prefix, Level = level, Stats = stats, Shape = shape, Cylinders = cylinders, Idle = idle, Names = names };
        }
        static int[] S(params int[] v) { return v; }
        static float[] B(params float[] v) { return v; }

        static List<VehicleSpec> all;
        static Dictionary<string, VehicleSpec> byId;

        public static IList<VehicleSpec> All { get { if (all == null) Make(); return all; } }

        public static VehicleSpec Find(string id)
        {
            if (all == null) Make();
            VehicleSpec v;
            return id != null && byId.TryGetValue(id, out v) ? v : null;
        }

        static void Make()
        {
            all = new List<VehicleSpec>();
            foreach (Family f in Families)
                for (int i = 0; i < f.Names.Length; i++)
                    all.Add(Create(f, i));
            all.Add(Royal(KingRide, "King Nisha Imperial", 0x1E6BFFu));
            all.Add(Royal(QueenRide, "Queen Ranjith Empress", 0xFF3FA4u));
            byId = new Dictionary<string, VehicleSpec>();
            foreach (VehicleSpec v in all) byId.Add(v.Id, v);
        }

        static VehicleSpec Create(Family f, int index)
        {
            string name = f.Names[index];
            string id = f.Prefix + "-" + Slug(name);
            uint seed = Hash(id);
            int level = f.Level + index * 2;
            VehicleSpec v = new VehicleSpec { Id = id, Name = name, Category = f.Category, UnlockLevel = level };
            v.Speed = Stat(f.Stats[0], index, ref seed);
            v.Acceleration = Stat(f.Stats[1], index, ref seed);
            v.Handling = Stat(f.Stats[2], index, ref seed);
            v.Braking = Stat(f.Stats[3], index, ref seed);
            v.Nitro = Stat(f.Stats[4], index, ref seed);
            v.Rarity = (Rarity)Math.Min(4, (level - 1) / 10 + (index >= 3 ? 1 : 0));
            v.Price = id == Starter ? 0 : RoundTo(400 + level * level * 55 + index * 350, 50);
            v.Trophies = level >= 15 ? (level - 12) * 4 : 0;
            v.Tokens = v.Rarity >= Rarity.Epic ? 1 + (level - 20) / 8 : 0;
            if (v.Tokens < 0) v.Tokens = 0;

            float[] s = f.Shape;
            v.Body = new BodyShape
            {
                Bike = s[1] < 1f, Wheels = s[1] < 1f ? 2 : 4,
                Length = Vary(s[0], 0.05f, ref seed), Width = Vary(s[1], 0.04f, ref seed), Height = Vary(s[2], 0.09f, ref seed),
                WheelRadius = Vary(s[3], 0.06f, ref seed), Ride = Vary(s[4], 0.12f, ref seed), Nose = Vary(s[5], 0.14f, ref seed),
                CabinStart = Vary(s[6], 0.08f, ref seed), CabinLength = Vary(s[7], 0.1f, ref seed), CabinHeight = Vary(s[8], 0.1f, ref seed),
                Wing = s[9] * (index % 2 == 0 ? 0.5f : 1.2f), Taper = Vary(s[10], 0.25f, ref seed),
                OpenWheels = f.Category == Category.Formula, OpenTop = f.Category == Category.Jeep && index % 2 == 0,
                Paint = Colour(ref seed)
            };
            v.Engine = Voice(f.Cylinders, f.Idle, ref seed);
            return v;
        }

        static VehicleSpec Royal(string id, string name, uint paint)
        {
            uint seed = Hash(id);
            VehicleSpec v = new VehicleSpec
            {
                Id = id, Name = name, Category = Category.Special, Rarity = Rarity.Royal,
                Speed = 95, Acceleration = 93, Handling = 94, Braking = 92, Nitro = 96,
                UnlockLevel = 45, Price = 150000, Trophies = 150, Tokens = 8
            };
            v.Body = new BodyShape
            {
                Wheels = 4, Length = id == KingRide ? 4.85f : 4.55f, Width = 2.08f, Height = 0.5f, WheelRadius = 0.38f, Ride = 0.1f,
                Nose = id == KingRide ? 1.45f : 1.25f, CabinStart = 1.55f, CabinLength = 1.7f, CabinHeight = 0.42f, Wing = 0.45f, Taper = 0.42f, Paint = paint
            };
            v.Engine = Voice(12, id == KingRide ? 40 : 50, ref seed);
            return v;
        }

        static EngineVoice Voice(int cylinders, float idle, ref uint seed)
        {
            return new EngineVoice
            {
                Electric = cylinders == 0, Cylinders = cylinders, IdleHz = Vary(idle, 0.12f, ref seed),
                Rasp = 0.2f + Unit(ref seed) * 0.7f, Whine = cylinders == 0 ? 0.7f + Unit(ref seed) * 0.3f : Unit(ref seed) * 0.35f
            };
        }

        static string Slug(string name) { return name.ToLowerInvariant().Replace(' ', '-'); }

        /// <summary>FNV-1a: stable across runtimes, unlike string.GetHashCode.</summary>
        static uint Hash(string s)
        {
            uint h = 2166136261u;
            foreach (char c in s) { h ^= c; h = unchecked(h * 16777619u); }
            return h == 0 ? 1u : h;
        }

        static float Unit(ref uint s) { s ^= s << 13; s ^= s >> 17; s ^= s << 5; return (s % 10000u) / 10000f; }
        static float Vary(float v, float part, ref uint s) { return v * (1f + (Unit(ref s) * 2f - 1f) * part); }
        static int Stat(int baseValue, int index, ref uint s) { return Math.Max(5, Math.Min(99, baseValue + index * 3 + (int)(Unit(ref s) * 7f) - 3)); }
        static int RoundTo(int v, int step) { return (v / step) * step; }

        static uint Colour(ref uint s)
        {
            uint[] palette = { 0xC8101Eu, 0x1456C8u, 0xF2B705u, 0x0F8A5Fu, 0xE8E8EEu, 0x141418u, 0xF25C05u, 0x6B2FBFu, 0x00A8B5u, 0xB5124Fu, 0x8E959Eu, 0x7A1F1Fu };
            return palette[(int)(Unit(ref s) * palette.Length) % palette.Length];
        }
    }
}
