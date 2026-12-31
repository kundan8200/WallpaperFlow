using System;
using System.Collections.Generic;

namespace WallpaperFlow
{
    // On-device Spotify-style recommendation and smart radio queue scorer.
    // Learns from likes, completed plays, early skips, language affinity, artist affinity,
    // recency cooldown, and artist diversity to pick the best next song.
    public class MusicRecommender
    {
        private readonly MusicTasteProfile _profile;
        private readonly Random _random = new Random();

        public MusicRecommender(MusicTasteProfile profile)
        {
            _profile = profile;
        }

        public bool IsLiked(MusicTrack track)
        {
            if (track == null || string.IsNullOrEmpty(track.Id)) return false;
            return _profile.LikedTrackIds.Contains(track.Id);
        }

        public bool ToggleLike(MusicTrack track)
        {
            if (track == null || string.IsNullOrEmpty(track.Id)) return false;
            bool nowLiked;
            if (_profile.LikedTrackIds.Contains(track.Id))
            {
                _profile.LikedTrackIds.Remove(track.Id);
                RemoveLikedCache(track.Id);
                AdjustScore(_profile.ArtistScores, track.Artist, -1.5);
                AdjustScore(_profile.LanguageScores, track.Language, -0.5);
                nowLiked = false;
            }
            else
            {
                _profile.LikedTrackIds.Add(track.Id);
                RemoveLikedCache(track.Id);
                _profile.LikedTracksCache.Add(track);
                AdjustScore(_profile.ArtistScores, track.Artist, 3.0);
                AdjustScore(_profile.LanguageScores, track.Language, 1.5);
                nowLiked = true;
            }
            _profile.Save();
            return nowLiked;
        }

        public void RecordPlayStart(MusicTrack track)
        {
            if (track == null || string.IsNullOrEmpty(track.Id)) return;
            _profile.RecentTrackIds.Remove(track.Id);
            _profile.RecentTrackIds.Insert(0, track.Id);
            while (_profile.RecentTrackIds.Count > 30)
            {
                _profile.RecentTrackIds.RemoveAt(_profile.RecentTrackIds.Count - 1);
            }
            for (int i = _profile.RecentTracksCache.Count - 1; i >= 0; i--)
            {
                if (_profile.RecentTracksCache[i] != null && string.Equals(_profile.RecentTracksCache[i].Id, track.Id, StringComparison.OrdinalIgnoreCase))
                {
                    _profile.RecentTracksCache.RemoveAt(i);
                }
            }
            _profile.RecentTracksCache.Insert(0, track);
            while (_profile.RecentTracksCache.Count > 35)
            {
                _profile.RecentTracksCache.RemoveAt(_profile.RecentTracksCache.Count - 1);
            }
            _profile.Save();
        }

        public void RecordPlayCompleted(MusicTrack track)
        {
            if (track == null || string.IsNullOrEmpty(track.Id)) return;
            int plays = GetInt(_profile.PlayCounts, track.Id) + 1;
            _profile.PlayCounts[track.Id] = plays;
            AdjustScore(_profile.ArtistScores, track.Artist, 1.4);
            AdjustScore(_profile.LanguageScores, track.Language, 0.8);
            _profile.Save();
        }

        public void RecordEarlySkip(MusicTrack track)
        {
            if (track == null || string.IsNullOrEmpty(track.Id)) return;
            int skips = GetInt(_profile.SkipCounts, track.Id) + 1;
            _profile.SkipCounts[track.Id] = skips;
            AdjustScore(_profile.ArtistScores, track.Artist, -1.0);
            AdjustScore(_profile.LanguageScores, track.Language, -0.3);
            _profile.Save();
        }

        public MusicTrack PickNextTrack(List<MusicTrack> pool, MusicTrack current, string activeLanguageFilter)
        {
            if (pool == null || pool.Count == 0) return null;

            List<MusicTrack> filtered = new List<MusicTrack>();
            foreach (MusicTrack t in pool)
            {
                if (t == null || string.IsNullOrEmpty(t.StreamUrl)) continue;
                if (string.IsNullOrEmpty(activeLanguageFilter) ||
                    string.Equals(activeLanguageFilter, "All", StringComparison.OrdinalIgnoreCase) ||
                    string.Equals(activeLanguageFilter, "Liked", StringComparison.OrdinalIgnoreCase) ||
                    string.Equals(activeLanguageFilter, "Local", StringComparison.OrdinalIgnoreCase) ||
                    string.Equals(t.Language, activeLanguageFilter, StringComparison.OrdinalIgnoreCase))
                {
                    filtered.Add(t);
                }
            }

            if (filtered.Count == 0) filtered = new List<MusicTrack>(pool);
            if (filtered.Count == 1) return filtered[0];

            string currentId = current != null ? current.Id : string.Empty;
            string currentArtist = current != null ? (current.Artist ?? string.Empty) : string.Empty;

            MusicTrack best = null;
            double bestScore = double.MinValue;

            foreach (MusicTrack candidate in filtered)
            {
                if (candidate == null || string.Equals(candidate.Id, currentId, StringComparison.OrdinalIgnoreCase))
                {
                    continue;
                }

                double score = ComputeTrackScore(candidate, currentArtist);
                if (score > bestScore)
                {
                    bestScore = score;
                    best = candidate;
                }
            }

            return best != null ? best : filtered[0];
        }

        public List<MusicTrack> RankTracks(List<MusicTrack> tracks, MusicTrack current)
        {
            List<MusicTrack> ranked = new List<MusicTrack>(tracks);
            string currentArtist = current != null ? (current.Artist ?? string.Empty) : string.Empty;
            Dictionary<string, double> scores = new Dictionary<string, double>(StringComparer.OrdinalIgnoreCase);
            foreach (MusicTrack t in ranked)
            {
                if (t != null && !scores.ContainsKey(t.Id))
                {
                    scores[t.Id] = ComputeTrackScore(t, currentArtist);
                }
            }

            ranked.Sort((a, b) =>
            {
                double sa = (a != null && scores.ContainsKey(a.Id)) ? scores[a.Id] : 0;
                double sb = (b != null && scores.ContainsKey(b.Id)) ? scores[b.Id] : 0;
                return sb.CompareTo(sa);
            });
            return ranked;
        }

        private double ComputeTrackScore(MusicTrack t, string currentArtist)
        {
            double score = 1.0;

            // Liked boost
            if (IsLiked(t)) score += 3.2;

            // Language affinity
            double langAffinity = GetDouble(_profile.LanguageScores, t.Language);
            score += Math.Max(-2.0, Math.Min(5.0, langAffinity * 0.45));

            // Artist affinity
            double artistAffinity = GetDouble(_profile.ArtistScores, t.Artist);
            score += Math.Max(-3.0, Math.Min(6.0, artistAffinity * 0.55));

            // Engagement (completed plays vs early skips)
            int plays = GetInt(_profile.PlayCounts, t.Id);
            int skips = GetInt(_profile.SkipCounts, t.Id);
            score += Math.Log(1.0 + plays) * 0.8;
            score -= Math.Min(5.0, skips * 1.4);

            // Prefer full-length playable tracks slightly over 30s previews when tied
            if (!t.IsPreview) score += 0.9;

            // Artist diversity penalty so the same artist doesn't repeat back-to-back
            if (!string.IsNullOrEmpty(currentArtist) &&
                string.Equals(t.Artist, currentArtist, StringComparison.OrdinalIgnoreCase))
            {
                score -= 3.2;
            }

            // Recency cooldown (most recently played tracks strongly deprioritized)
            int recentIdx = _profile.RecentTrackIds.IndexOf(t.Id);
            if (recentIdx >= 0)
            {
                double penalty = Math.Max(0.6, 5.0 - (recentIdx * 0.25));
                score -= penalty;
            }

            // Small exploration jitter so smart radio feels alive and varied
            score += _random.NextDouble() * 0.95;
            return score;
        }

        private void RemoveLikedCache(string id)
        {
            for (int i = _profile.LikedTracksCache.Count - 1; i >= 0; i--)
            {
                if (_profile.LikedTracksCache[i] != null &&
                    string.Equals(_profile.LikedTracksCache[i].Id, id, StringComparison.OrdinalIgnoreCase))
                {
                    _profile.LikedTracksCache.RemoveAt(i);
                }
            }
        }

        private static void AdjustScore(Dictionary<string, double> map, string key, double delta)
        {
            if (string.IsNullOrEmpty(key)) return;
            double current = GetDouble(map, key);
            double updated = Math.Max(-10.0, Math.Min(30.0, current + delta));
            map[key] = updated;
        }

        private static double GetDouble(Dictionary<string, double> map, string key)
        {
            double val;
            if (!string.IsNullOrEmpty(key) && map.TryGetValue(key, out val)) return val;
            return 0.0;
        }

        private static int GetInt(Dictionary<string, int> map, string key)
        {
            int val;
            if (!string.IsNullOrEmpty(key) && map.TryGetValue(key, out val)) return val;
            return 0;
        }
    }
}
