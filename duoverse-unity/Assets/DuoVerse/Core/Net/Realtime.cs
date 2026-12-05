// Pure C# (C# 5 syntax, no UnityEngine) so it can be tested without a Unity Editor.
using System;
using System.Collections.Generic;
using System.Globalization;
using System.Text;

namespace DuoVerse.Core.Net
{
    /// <summary>The few Supabase Realtime (Phoenix channel) messages the game needs for a
    /// private two-player room. Game data travels as one delimited string.</summary>
    public static class Realtime
    {
        public const string Event = "duo";
        const string Alphabet = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
        public const int CodeLength = 6;

        public static string SocketUrl(string projectUrl, string key)
        {
            string host = projectUrl.Trim().TrimEnd('/');
            if (host.StartsWith("https://")) host = "wss://" + host.Substring(8);
            return host + "/realtime/v1/websocket?apikey=" + Uri.EscapeDataString(key.Trim()) + "&vsn=1.0.0";
        }

        public static string NewCode()
        {
            byte[] bytes = Guid.NewGuid().ToByteArray();
            var s = new StringBuilder();
            // Skip the bytes of a GUID that carry fixed version bits.
            int[] use = { 0, 1, 2, 3, 4, 5 };
            foreach (int i in use) s.Append(Alphabet[bytes[i + 10] % Alphabet.Length]);
            return s.ToString();
        }

        /// <summary>Upper-cased code, or null if it cannot be a room code.</summary>
        public static string CleanCode(string typed)
        {
            if (typed == null) return null;
            string s = typed.Trim().ToUpperInvariant().Replace(" ", "").Replace("-", "");
            if (s.Length != CodeLength) return null;
            foreach (char c in s) if (Alphabet.IndexOf(c) < 0) return null;
            return s;
        }

        public static string Topic(string code) { return "realtime:duoverse-room-" + code; }

        public static string Join(string code, int reference)
        {
            return "{\"topic\":\"" + Topic(code) + "\",\"event\":\"phx_join\",\"payload\":{\"config\":{\"broadcast\":{\"self\":false,\"ack\":false},\"presence\":{\"key\":\"\"},\"private\":false}},\"ref\":\""
                + reference + "\",\"join_ref\":\"1\"}";
        }

        public static string Heartbeat(int reference)
        {
            return "{\"topic\":\"phoenix\",\"event\":\"heartbeat\",\"payload\":{},\"ref\":\"" + reference + "\"}";
        }

        public static string Send(string code, string data, int reference)
        {
            return "{\"topic\":\"" + Topic(code) + "\",\"event\":\"broadcast\",\"payload\":{\"type\":\"broadcast\",\"event\":\"" + Event
                + "\",\"payload\":{\"d\":\"" + Safe(data) + "\"}},\"ref\":\"" + reference + "\",\"join_ref\":\"1\"}";
        }

        /// <summary>Removes characters that would need escaping; no message uses them.</summary>
        public static string Safe(string s)
        {
            var b = new StringBuilder();
            foreach (char c in s ?? "") if (c >= ' ' && c != '"' && c != '\\') b.Append(c);
            return b.ToString();
        }

        /// <summary>The game data of a received broadcast, or null for any other message.</summary>
        public static string Data(string message)
        {
            if (message == null || message.IndexOf("\"broadcast\"", StringComparison.Ordinal) < 0 || message.IndexOf("\"" + Event + "\"", StringComparison.Ordinal) < 0) return null;
            int at = message.IndexOf("\"d\":\"", StringComparison.Ordinal);
            if (at < 0) return null;
            int end = message.IndexOf('"', at + 5);
            return end < 0 ? null : message.Substring(at + 5, end - at - 5);
        }

        public static bool Joined(string message)
        {
            return message != null && message.IndexOf("\"phx_reply\"", StringComparison.Ordinal) >= 0
                && message.IndexOf("\"status\":\"ok\"", StringComparison.Ordinal) >= 0 && message.IndexOf("duoverse-room-", StringComparison.Ordinal) >= 0;
        }

        public static bool Refused(string message)
        {
            return message != null && message.IndexOf("duoverse-room-", StringComparison.Ordinal) >= 0
                && (message.IndexOf("\"status\":\"error\"", StringComparison.Ordinal) >= 0 || message.IndexOf("\"phx_error\"", StringComparison.Ordinal) >= 0);
        }
    }

    /// <summary>One player's position as sent ten times a second.</summary>
    public struct PlayerPose
    {
        public float X, Y, Z, Yaw, Speed, Steer, Time;
        public bool InVehicle, Nitro, Brake;
        public int Lap, Next;

        public string Pack(string sender)
        {
            CultureInfo c = CultureInfo.InvariantCulture;
            int flags = (InVehicle ? 1 : 0) | (Nitro ? 2 : 0) | (Brake ? 4 : 0);
            return string.Join("|", new[]
            {
                "P", sender, X.ToString("0.00", c), Y.ToString("0.00", c), Z.ToString("0.00", c), Yaw.ToString("0.0", c), Speed.ToString("0.0", c),
                Steer.ToString("0.00", c), flags.ToString(c), Lap.ToString(c), Next.ToString(c), Time.ToString("0.00", c)
            });
        }

        public static bool Unpack(string[] f, out PlayerPose p)
        {
            p = new PlayerPose();
            if (f == null || f.Length < 12 || f[0] != "P") return false;
            CultureInfo c = CultureInfo.InvariantCulture;
            NumberStyles n = NumberStyles.Float;
            int flags;
            if (!float.TryParse(f[2], n, c, out p.X) || !float.TryParse(f[3], n, c, out p.Y) || !float.TryParse(f[4], n, c, out p.Z)
                || !float.TryParse(f[5], n, c, out p.Yaw) || !float.TryParse(f[6], n, c, out p.Speed) || !float.TryParse(f[7], n, c, out p.Steer)
                || !int.TryParse(f[8], out flags) || !int.TryParse(f[9], out p.Lap) || !int.TryParse(f[10], out p.Next) || !float.TryParse(f[11], n, c, out p.Time)) return false;
            if (float.IsNaN(p.X) || float.IsInfinity(p.X) || Math.Abs(p.X) > 100000f || Math.Abs(p.Z) > 100000f || Math.Abs(p.Y) > 10000f) return false;
            p.InVehicle = (flags & 1) != 0; p.Nitro = (flags & 2) != 0; p.Brake = (flags & 4) != 0;
            return true;
        }
    }
}
