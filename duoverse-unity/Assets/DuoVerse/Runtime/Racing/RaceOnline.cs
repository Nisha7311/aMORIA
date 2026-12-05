using DuoVerse.Core.Net;
using DuoVerse.Core.Racing;
using UnityEngine;

namespace DuoVerse
{
    /// <summary>The two-phone part of a race: both load, agree to start, then each shows
    /// the other from the positions received. Each phone judges its own driving.</summary>
    public partial class RaceDirector
    {
        RemotePlayer remote;
        Racer rival;
        float waited, nextReady, nextPose;
        bool rivalLost;

        void JoinRemote()
        {
            remote = new GameObject("Partner player").AddComponent<RemotePlayer>();
        }

        /// <summary>Holds the countdown until both phones have the race loaded.</summary>
        bool Handshake()
        {
            // The partner is added to the standings once the tracker exists.
            if (rival == null && tracker != null)
            {
                Online r = Online.Room;
                rival = tracker.Add(r != null && r.Partner != null ? r.Partner.title + " " + r.Partner.name : "Partner");
                racers.Add(rival);
            }
            Online room = Online.Room;
            if (room == null) { Quit(); return false; }
            if (room.Go) return true;
            waited += Time.unscaledDeltaTime;
            if (waited > 30f) { Quit(); return false; }
            if (room.Host)
            {
                if (!room.PeerReady) return false;
                room.Go = true;
                room.Send("G", room.Seed.ToString());
                return true;
            }
            if (Time.unscaledTime >= nextReady) { nextReady = Time.unscaledTime + 0.5f; room.Send("R", room.Seed.ToString()); }
            return false;
        }

        void TrackRemote()
        {
            Online room = Online.Room;
            if (room == null || rival == null) return;
            if (Time.time >= nextPose)
            {
                nextPose = Time.time + 0.1f;
                Transform t = player.transform;
                Racer me = racers[0];
                room.SendPose(new PlayerPose
                {
                    X = t.position.x, Y = t.position.y, Z = t.position.z, Yaw = t.eulerAngles.y, Speed = player.Forward,
                    Steer = player.input.Steer, InVehicle = true, Nitro = player.Boosting, Brake = player.input.Brake, Lap = me.Lap, Next = me.Next, Time = clock
                });
            }
            rivalLost = room.Partner == null || Time.unscaledTime - room.PeerPoseAt > 6f && clock > 8f && room.PeerFinish < 0;
            if (room.PeerFinish >= 0 && !rival.Finished)
            {
                rival.Finished = true; rival.FinishTime = room.PeerFinish; rival.Lap = tracker.Laps;
            }
            else if (Time.unscaledTime - room.PeerPoseAt < 1f)
            {
                // Their own phone counts their laps; this phone only measures the gap.
                PlayerPose p = room.PeerPose;
                rival.Lap = Mathf.Clamp(p.Lap, 0, tracker.Laps);
                rival.Next = Mathf.Clamp(p.Next, 0, tracker.Count - 1);
                float dx = tracker.Points[rival.Next * 2] - p.X, dz = tracker.Points[rival.Next * 2 + 1] - p.Z;
                rival.ToNext = Mathf.Sqrt(dx * dx + dz * dz);
            }
        }

        string OnlineStatus(string normal)
        {
            Online room = Online.Room;
            if (room == null || !room.Connected) return "Connection lost. Reconnecting...";
            if (!room.Go) return "Waiting for your partner to load...";
            if (rivalLost) return "Partner's connection is weak or lost";
            return normal;
        }
    }
}
