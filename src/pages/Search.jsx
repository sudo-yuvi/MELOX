import React, { useEffect, useState } from 'react';
import { AlertCircle, Loader2, Search as SearchIcon } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import {
  getDailySearchUsage,
  hasYouTubeApiKey,
  searchYouTubeTracks,
} from '../services/youtube';
import SongRow from '../components/SongRow';

export default function Search() {
  const { user, searchQuery, setSearchQuery, learnFromText } = usePlayer();
  const [results, setResults] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [usage, setUsage] = useState(() => getDailySearchUsage(user?.id));

  const apiConfigured = hasYouTubeApiKey();

  useEffect(() => {
    setUsage(getDailySearchUsage(user?.id));
  }, [user?.id]);

  useEffect(() => {
    const trimmed = searchQuery.trim();
    if (!trimmed) {
      setResults([]);
      setError('');
      setLoading(false);
      return;
    }

    if (!apiConfigured) {
      setResults([]);
      setError('MISSING_API_KEY');
      return;
    }

    if (trimmed.length < 2) {
      setResults([]);
      setError('');
      setLoading(false);
      return;
    }

    const controller = new AbortController();
    const timer = setTimeout(async () => {
      setLoading(true);
      setError('');
      try {
        const tracks = await searchYouTubeTracks(trimmed, controller.signal, 18, {
          userId: user?.id,
          enforceLimit: true,
        });
        learnFromText(trimmed);
        setResults(tracks);
        setUsage(getDailySearchUsage(user?.id));
      } catch (err) {
        if (err.name !== 'AbortError') {
          setError(err.message || 'Failed to search YouTube');
          setResults([]);
          setUsage(getDailySearchUsage(user?.id));
        }
      } finally {
        setLoading(false);
      }
    }, 900);

    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [searchQuery, apiConfigured, user?.id]);

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-bold text-white">Search Music</h1>
          <p className="text-sm text-zinc-400">
            Search songs, artists, and music videos.
          </p>
        </div>

        <div className="flex items-center gap-2 self-start sm:self-auto">
          <span
            className={`rounded-full border px-3 py-1 text-xs font-medium ${
              usage.remaining === 0
                ? 'border-red-500/30 bg-red-500/10 text-red-300'
                : 'border-white/10 bg-white/5 text-zinc-300'
            }`}
          >
            {usage.remaining} / {usage.limit} searches left today
          </span>
          {searchQuery && (
            <button
              onClick={() => setSearchQuery('')}
              className="rounded-lg border border-white/10 px-3 py-1.5 text-xs text-zinc-300 hover:bg-white/5"
            >
              Clear search
            </button>
          )}
        </div>
      </div>

      {error === 'MISSING_API_KEY' && (
        <div className="flex items-start gap-3 rounded-xl border border-amber-500/25 bg-amber-500/10 p-4 text-xs text-amber-200">
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-amber-400" />
          <div className="space-y-1">
            <p className="font-semibold">YouTube API key not configured</p>
            <p className="text-amber-200/80">
              Copy <code>.env.example</code> to <code>.env</code> and set{' '}
              <code>VITE_YOUTUBE_API_KEY</code> to search all songs directly from YouTube.
            </p>
          </div>
        </div>
      )}

      {error === 'DAILY_SEARCH_LIMIT_REACHED' && (
        <div className="flex items-start gap-3 rounded-xl border border-amber-500/25 bg-amber-500/10 p-4 text-xs text-amber-200">
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-amber-400" />
          <div className="space-y-1">
            <p className="font-semibold">Daily search limit reached (10 / 10)</p>
            <p className="text-amber-200/80">
              You can make 10 new searches per account each day. You can still play songs from
              Home, Your Library, History, or already-cached searches today.
            </p>
          </div>
        </div>
      )}

      {error && error !== 'MISSING_API_KEY' && error !== 'DAILY_SEARCH_LIMIT_REACHED' && (
        <div className="flex items-start gap-3 rounded-xl border border-red-500/25 bg-red-500/10 p-4 text-xs text-red-200">
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-400" />
          <span>{error}</span>
        </div>
      )}

      {loading ? (
        <div className="flex items-center justify-center gap-2 py-16 text-sm text-zinc-400">
          <Loader2 className="h-5 w-5 animate-spin text-emerald-400" />
          <span>Searching YouTube...</span>
        </div>
      ) : results.length === 0 ? (
        <div className="flex flex-col items-center justify-center rounded-2xl border border-dashed border-white/10 py-16 text-center">
          <SearchIcon className="mb-3 h-10 w-10 text-zinc-600" />
          <p className="text-sm font-medium text-zinc-300">
            {searchQuery.trim()
              ? `No results found for “${searchQuery}”`
              : 'Search for any song, artist, or video'}
          </p>
          <p className="mt-1 text-xs text-zinc-500">Try a different song name or artist.</p>
        </div>
      ) : (
        <div className="space-y-1 rounded-2xl border border-white/10 bg-zinc-900/40 p-2">
          {results.map((track, idx) => (
            <SongRow
              key={track.youtube_video_id}
              track={track}
              index={idx}
              queueContext={results}
            />
          ))}
        </div>
      )}
    </div>
  );
}
