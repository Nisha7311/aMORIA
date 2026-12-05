// Live check: two sockets join one random room and exchange messages. Writes no data.
using System;
using System.Net.WebSockets;
using System.Text;
using System.Threading;
using DuoVerse.Core.Net;

public static class RealtimeLive
{
    static void Send(ClientWebSocket s, string text)
    {
        s.SendAsync(new ArraySegment<byte>(Encoding.UTF8.GetBytes(text)), WebSocketMessageType.Text, true, CancellationToken.None).Wait(8000);
    }

    static string Receive(ClientWebSocket s, Func<string, bool> wanted, int milliseconds)
    {
        var limit = new CancellationTokenSource(milliseconds);
        var buffer = new byte[16384];
        try
        {
            while (true)
            {
                var all = new StringBuilder();
                WebSocketReceiveResult r;
                do
                {
                    var task = s.ReceiveAsync(new ArraySegment<byte>(buffer), limit.Token);
                    task.Wait();
                    r = task.Result;
                    all.Append(Encoding.UTF8.GetString(buffer, 0, r.Count));
                } while (!r.EndOfMessage);
                if (r.MessageType == WebSocketMessageType.Close) return null;
                string text = all.ToString();
                if (wanted(text)) return text;
            }
        }
        catch (Exception) { return null; }
    }

    public static string Run(string url, string key)
    {
        System.Net.ServicePointManager.SecurityProtocol = System.Net.SecurityProtocolType.Tls12;
        string code = Realtime.NewCode();
        var a = new ClientWebSocket();
        var b = new ClientWebSocket();
        try
        {
            var address = new Uri(Realtime.SocketUrl(url, key));
            if (!a.ConnectAsync(address, CancellationToken.None).Wait(15000) || !b.ConnectAsync(address, CancellationToken.None).Wait(15000)) return "connect timed out";
            Send(a, Realtime.Join(code, 1));
            Send(b, Realtime.Join(code, 1));
            string ja = Receive(a, m => Realtime.Joined(m) || Realtime.Refused(m), 10000);
            if (ja == null || !Realtime.Joined(ja)) return "first join failed";
            string jb = Receive(b, m => Realtime.Joined(m) || Realtime.Refused(m), 10000);
            if (jb == null || !Realtime.Joined(jb)) return "second join failed";
            var p = new PlayerPose { X = 12.5f, Z = -3.25f, Yaw = 90, InVehicle = true, Lap = 1, Next = 4, Time = 2.5f };
            var watch = System.Diagnostics.Stopwatch.StartNew();
            Send(a, Realtime.Send(code, p.Pack("hostid"), 2));
            string got = Receive(b, m => Realtime.Data(m) != null, 10000);
            if (got == null) return "message not delivered";
            long ms = watch.ElapsedMilliseconds;
            PlayerPose q;
            if (!PlayerPose.Unpack(Realtime.Data(got).Split('|'), out q) || q.X != 12.5f || !q.InVehicle || q.Next != 4) return "message damaged";
            Send(b, Realtime.Send(code, "H|guestid|hello", 2));
            string back = Receive(a, m => Realtime.Data(m) != null, 10000);
            if (back == null || Realtime.Data(back) != "H|guestid|hello") return "reply not delivered";
            return "OK: both joined, delivery both ways; one-way delivery " + ms + " ms from this PC";
        }
        catch (Exception e) { return "error: " + e.GetBaseException().Message; }
        finally { a.Dispose(); b.Dispose(); }
    }
}
