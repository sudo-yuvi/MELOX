import React, { useEffect, useState } from 'react';
import { AlertCircle, Loader2, Search as SearchIcon } from 'lucide-react';
import { SAMPLE_TRACKS } from '../data/mockTracks';
import { usePlayer } from '../context/PlayerContext';
import { hasYouTubeApiKey, searchYouTubeTracks } from '../services/youtube';
import SongRow from '../components/SongRow';

export default function Search() {
  const { searchQuery, setSearchQuery } = usePlayer();
  const [results, setResults] = useState(SAMPLE_TRACKS);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const apiConfigured = hasYouTubeApiKey();

  useEffect(() => {
    const trimmed = searchQuery.trim();
    if (!trimmed) {
      setResults(SAMPLE_TRACKS);
      setError('');
      setLoading(false);
      return;
    }

    if (!apiConfigured) {
      const q = trimmed.toLowerCase();
      setResults(
        SAMPLE_TRACKS.filter(
          (track) =>
            track.title.toLowerCase().includes(q) ||
            track.channel_title.toLowerCase().includes(q)
        )
      );
      setError('MISSING_API_KEY');
      return;
    }

    const controller = new AbortController();
    const timer = setTimeout(async () => {
      setLoading(true);
      setError('');
      try {
        const tracks = await searchYouTubeTracks(trimmed, controller.signal);
        setResults(tracks);
      } catch (err) {
        if (err.name !== 'AbortError') {
          setError(err.message || 'Failed to search YouTube');
          setResults([]);
        }
      } finally {
        setLoading(false);
      }
    }, 400);

    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [searchQuery, apiConfigured]);

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-bold text-white">Search Music</h1>
          <p className="text-sm text-zinc-400">
            {apiConfigured
              ? 'Live YouTube Data API v3 search'
              : 'Add VITE_YOUTUBE_API_KEY in .env for live YouTube search (showing sample catalog)'}
          </p>
        </div>
        {searchQuery && (
          <button
            onClick={() => setSearchQuery('')}
            className="self-start rounded-lg border border-white/10 px-3 py-1.5 text-xs text-zinc-300 hover:bg-white/5"
          >
            Clear search
          </button>
        )}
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

      {error && error !== 'MISSING_API_KEY' && (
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
            No results found for &ldquo;{searchQuery}&rdquo;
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
