using System;
using System.Collections.Concurrent;
using System.Globalization;
using System.Net.WebSockets;
using System.Text;
using System.Threading;
using System.Threading.Tasks;
using DuoVerse.Core.Net;
using DuoVerse.Core.Racing;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>How the other player looks, as they describe themselves.</summary>
    public class Peer
    {
        public string id, name, scene;
        public bool second;
        public Owned look = new Owned();
    }

    /// <summary>A private room for two phones over Supabase Realtime. The room code is the
    /// only key to it: account-based identity arrives with the Amoria integration.
    /// Survives scene changes and reconnects after a lost connection.</summary>
    public class Online : MonoBehaviour
    {
        [Serializable] class Config { public string url, key; }

        public static Online Room { get; private set; }

        public string Code { get; private set; }
        public bool Host { get; private set; }
        public bool Connected { get; private set; }
        public Peer Partner { get; private set; }
        public int Version { get; private set; }
        public string Problem { get; private set; }

        public PlayerPose PeerPose;
        public float PeerPoseAt = -100f;
        public bool PeerReady, Go;
        public float PeerFinish = -1f;
        public int Seed;

        readonly ConcurrentQueue<string> inbox = new ConcurrentQueue<string>();
        readonly string me = Guid.NewGuid().ToString("N").Substring(0, 8);
        readonly SemaphoreSlim gate = new SemaphoreSlim(1, 1);
        ClientWebSocket socket;
        CancellationTokenSource stop;
        Config config;
        volatile bool linkUp;
        volatile string fault;
        int reference = 1;
        float nextHello, nextBeat, heard = -100f, nextRepeat, repeatUntil, finishTime = -1f;
        string starting;

        public static bool Available { get { return Resources.Load<TextAsset>("online") != null; } }

        public static Online Open(string code, bool host)
        {
            Close();
            TextAsset file = Resources.Load<TextAsset>("online");
            if (file == null) return null;
            var go = new GameObject("Online room");
            DontDestroyOnLoad(go);
            Online room = go.AddComponent<Online>();
            room.config = JsonUtility.FromJson<Config>(file.text);
            room.Code = code; room.Host = host;
            room.stop = new CancellationTokenSource();
            Room = room;
            Task.Run(() => room.Link(room.stop.Token));
            return room;
        }

        public static void Close()
        {
            if (Room == null) return;
            Online room = Room;
            Room = null;
            room.Send("B");
            room.stop.CancelAfter(600);
            Destroy(room.gameObject, 0.8f);
        }

        /// <summary>Keeps one connection alive, waiting longer after each failure.</summary>
        async Task Link(CancellationToken cancel)
        {
            int wait = 1;
            var buffer = new byte[8192];
            while (!cancel.IsCancellationRequested)
            {
                try
                {
                    using (var s = new ClientWebSocket())
                    {
                        await s.ConnectAsync(new Uri(Realtime.SocketUrl(config.url, config.key)), cancel);
                        socket = s;
                        await Transmit(Realtime.Join(Code, Interlocked.Increment(ref reference)));
                        while (s.State == WebSocketState.Open && !cancel.IsCancellationRequested)
                        {
                            var text = new StringBuilder();
                            WebSocketReceiveResult r;
                            do
                            {
                                r = await s.ReceiveAsync(new ArraySegment<byte>(buffer), cancel);
                                text.Append(Encoding.UTF8.GetString(buffer, 0, r.Count));
                            } while (!r.EndOfMessage && text.Length < 65536);
                            if (r.MessageType == WebSocketMessageType.Close) break;
                            string message = text.ToString();
                            if (Realtime.Joined(message)) { linkUp = true; fault = null; wait = 1; }
                            else if (Realtime.Refused(message)) { fault = "The server refused the room"; break; }
                            else
                            {
                                string data = Realtime.Data(message);
                                if (data != null && inbox.Count < 500) inbox.Enqueue(data);
                            }
                        }
                    }
                }
                catch (OperationCanceledException) { break; }
                catch (Exception e) { fault = "Connection lost: " + e.GetBaseException().Message; }
                linkUp = false;
                socket = null;
                try { await Task.Delay(wait * 1000, cancel); } catch (OperationCanceledException) { break; }
                wait = Math.Min(8, wait * 2);
            }
            linkUp = false;
        }

        async Task Transmit(string message)
        {
            ClientWebSocket s = socket;
            if (s == null || s.State != WebSocketState.Open) return;
            await gate.WaitAsync();
            try { await s.SendAsync(new ArraySegment<byte>(Encoding.UTF8.GetBytes(message)), WebSocketMessageType.Text, true, stop.Token); }
            catch (Exception e) { fault = "Send failed: " + e.GetBaseException().Message; }
            finally { gate.Release(); }
        }

        void Raw(string data)
        {
            if (!linkUp) return;
            var ignored = Transmit(Realtime.Send(Code, data, Interlocked.Increment(ref reference)));
        }

        public void Send(string type, params string[] fields)
        {
            Raw(type + "|" + me + (fields.Length > 0 ? "|" + string.Join("|", fields) : ""));
        }

        public void SendPose(PlayerPose p) { if (Partner != null) Raw(p.Pack(me)); }

        string Hello()
        {
            Career c = GameState.Career;
            Owned o = c.Find(c.Active.selected);
            return string.Join("|", new[]
            {
                "H", me, Host ? "host" : "guest", c.Data.queenActive ? "2" : "1", Clean(c.Active.name), o.id, o.paint.ToString(), o.neon.ToString(),
                o.rims.ToString(), o.spoiler.ToString(), o.kit.ToString(), UnityEngine.SceneManagement.SceneManager.GetActiveScene().name
            });
        }

        static string Clean(string s) { return Realtime.Safe(s).Replace("|", ""); }

        /// <summary>The host starts a race for both; repeated until the guest answers.</summary>
        public void StartRace(Mode mode)
        {
            if (!Host || Partner == null) return;
            Seed = UnityEngine.Random.Range(1, 100000);
            starting = "S|" + (int)mode + "|" + Seed;
            ResetRace();
            repeatUntil = Time.unscaledTime + 20f; nextRepeat = 0;
            GameState.StartOnlineRace(mode, Seed);
        }

        public void StartWorld()
        {
            if (!Host || Partner == null) return;
            starting = "W";
            repeatUntil = Time.unscaledTime + 6f; nextRepeat = 0;
            GameState.Go(GameState.WorldScene);
        }

        void ResetRace() { PeerReady = false; Go = false; PeerFinish = -1f; finishTime = -1f; PeerPoseAt = -100f; }

        public void Finished(float time) { finishTime = time; repeatUntil = Time.unscaledTime + 12f; starting = null; nextRepeat = 0; }

        void Update()
        {
            float now = Time.unscaledTime;
            bool up = linkUp;
            if (up != Connected) { Connected = up; Version++; }
            if (Problem != fault) { Problem = fault; Version++; }
            string data;
            while (inbox.TryDequeue(out data)) Handle(data.Split('|'));
            if (Partner != null && now - heard > 10f) { Partner = null; Version++; }
            if (!up) return;
            if (now >= nextBeat) { nextBeat = now + 25f; var ignored = Transmit(Realtime.Heartbeat(Interlocked.Increment(ref reference))); }
            if (now >= nextHello) { nextHello = now + (Partner == null ? 1.2f : 3f); Raw(Hello()); }
            if (now >= nextRepeat && now < repeatUntil)
            {
                nextRepeat = now + 1f;
                if (finishTime >= 0) Send("F", finishTime.ToString("0.00", CultureInfo.InvariantCulture), Seed.ToString());
                else if (starting == "W") Send("W");
                else if (starting != null && !PeerReady) { string[] p = starting.Split('|'); Send(p[0], p[1], p[2]); }
            }
        }

        void Handle(string[] f)
        {
            if (f.Length < 2 || f[1] == me) return;
            if (f[0] == "H")
            {
                if (f.Length < 12 || f[2] == (Host ? "host" : "guest")) return;
                // The first partner holds the place until they go quiet; others are ignored.
                if (Partner != null && Partner.id != f[1]) return;
                if (VehicleCatalog.Find(f[5]) == null) return;
                bool fresh = Partner == null;
                if (fresh) Partner = new Peer { id = f[1] };
                uint paint, neon; int rims, spoiler, kit;
                uint.TryParse(f[6], out paint); uint.TryParse(f[7], out neon);
                int.TryParse(f[8], out rims); int.TryParse(f[9], out spoiler); int.TryParse(f[10], out kit);
                bool changed = fresh || Partner.look.id != f[5] || Partner.scene != f[11];
                Partner.second = f[3] == "2";
                Partner.name = Career.CleanName(f[4]) ?? "Partner";
                // The partner's own name replaces whatever this phone had for them.
                Career mine = GameState.Career;
                if (!Career.IsPlaceholderName(Partner.name) && mine.Rename(mine.Partner, Partner.name)) { GameState.Save(); Version++; }
                Partner.scene = f[11];
                Partner.look = new Owned { id = f[5], paint = paint, neon = neon, rims = Mathf.Clamp(rims, 0, 4), spoiler = Mathf.Clamp(spoiler, 0, 3), kit = Mathf.Clamp(kit, 0, 2) };
                heard = Time.unscaledTime;
                if (changed) { Version++; nextHello = 0; }
                return;
            }
            if (Partner == null || f[1] != Partner.id) return;
            heard = Time.unscaledTime;
            PlayerPose pose;
            int mode, seed;
            switch (f[0])
            {
                case "P":
                    if (PlayerPose.Unpack(f, out pose)) { PeerPose = pose; PeerPoseAt = Time.unscaledTime; }
                    break;
                case "S":
                    if (!Host && f.Length >= 4 && int.TryParse(f[2], out mode) && int.TryParse(f[3], out seed) && seed != Seed && Enum.IsDefined(typeof(Mode), mode))
                    {
                        Seed = seed; ResetRace(); starting = null; repeatUntil = 0;
                        GameState.StartOnlineRace((Mode)mode, seed);
                    }
                    break;
                case "W":
                    if (!Host && UnityEngine.SceneManagement.SceneManager.GetActiveScene().name != GameState.WorldScene) GameState.Go(GameState.WorldScene);
                    break;
                case "R":
                    if (Host && f.Length >= 3 && f[2] == Seed.ToString()) { PeerReady = true; if (Go) Send("G", Seed.ToString()); }
                    break;
                case "G":
                    if (!Host && f.Length >= 3 && f[2] == Seed.ToString()) Go = true;
                    break;
                case "F":
                    float t;
                    if (f.Length >= 4 && f[3] == Seed.ToString() && float.TryParse(f[2], NumberStyles.Float, CultureInfo.InvariantCulture, out t)) PeerFinish = t;
                    break;
                case "B":
                    Partner = null; Version++;
                    break;
            }
        }

        void OnDestroy() { if (stop != null) stop.Cancel(); if (Room == this) Room = null; }

        void OnApplicationPause(bool paused) { if (!paused) { nextHello = 0; nextBeat = 0; } }
    }
}
