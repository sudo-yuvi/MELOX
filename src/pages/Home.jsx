import React, { useEffect, useState } from 'react';
import { Heart, ListMusic, Loader2, Music, Search, Sparkles } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import { fetchPersonalizedMusic, hasYouTubeApiKey } from '../services/youtube';
import SongCard from '../components/SongCard';

export default function Home() {
  const { user, settings, history, playlists, favourites, navigate } = usePlayer();
  const [discoveryTracks, setDiscoveryTracks] = useState([]);
  const [loading, setLoading] = useState(false);
  const apiConfigured = hasYouTubeApiKey();

  const preferredLanguages = Array.isArray(settings.preferredLanguages)
    ? settings.preferredLanguages
    : ['Hindi'];
  const learnedLanguages = Array.isArray(settings.learnedLanguages)
    ? settings.learnedLanguages
    : [];
  const recentQueries = Array.isArray(settings.recentQueries) ? settings.recentQueries : [];

  const activeLanguageLabels = preferredLanguages.includes('All')
    ? ['All Languages', ...learnedLanguages]
    : Array.from(new Set([...preferredLanguages, ...learnedLanguages]));

  const displayName = settings.displayName?.trim() || user?.name?.split(' ')[0] || '';

  useEffect(() => {
    if (!apiConfigured) return;

    const controller = new AbortController();
    setLoading(true);
    fetchPersonalizedMusic({
      preferredLanguages,
      learnedLanguages,
      recentQueries,
      signal: controller.signal,
    })
      .then((tracks) => {
        if (tracks.length > 0) {
          setDiscoveryTracks(tracks);
        }
      })
      .catch((err) => {
        if (err.name !== 'AbortError') {
          setDiscoveryTracks([]);
        }
      })
      .finally(() => {
        setLoading(false);
      });

    return () => controller.abort();
  }, [
    apiConfigured,
    preferredLanguages.join(','),
    learnedLanguages.join(','),
    recentQueries.join(','),
  ]);

  const hour = new Date().getHours();
  const greeting =
    hour < 12 ? 'Good morning' : hour < 18 ? 'Good afternoon' : 'Good evening';

  return (
    <div className="space-y-8">
      <section className="relative overflow-hidden rounded-2xl border border-emerald-500/20 bg-gradient-to-br from-emerald-950/70 via-zinc-900/95 to-zinc-950 p-7 shadow-xl shadow-black/30">
        <div className="pointer-events-none absolute -top-20 -right-16 h-64 w-64 rounded-full bg-emerald-500/15 blur-3xl" />
        <div className="pointer-events-none absolute -bottom-24 left-1/3 h-56 w-56 rounded-full bg-teal-500/10 blur-3xl" />

        <div className="relative flex flex-col justify-between gap-6 lg:flex-row lg:items-center">
          <div className="space-y-2.5">
            <div className="inline-flex items-center gap-2 rounded-full border border-emerald-400/20 bg-emerald-500/10 px-3 py-1 text-xs font-medium text-emerald-300 backdrop-blur-sm">
              <Sparkles className="h-3.5 w-3.5" />
              <span>
                {greeting}
                {displayName ? `, ${displayName}` : ''} &middot; MELOX
              </span>
            </div>
            <h1 className="bg-gradient-to-r from-white via-zinc-100 to-emerald-200 bg-clip-text text-2xl font-bold tracking-tight text-transparent sm:text-3xl">
              Your personal music space
            </h1>
            <p className="max-w-xl text-sm text-zinc-400">
              Search tracks, build playlists, and keep your listening history organized in one
              clean desktop player.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-3">
            <button
              onClick={() => navigate('search')}
              className="flex items-center gap-2 rounded-xl bg-emerald-500 px-4 py-2.5 text-sm font-semibold text-zinc-950 shadow-lg shadow-emerald-500/20 transition hover:bg-emerald-400"
            >
              <Search className="h-4 w-4" />
              <span>Explore Music</span>
            </button>
            <button
              onClick={() => navigate('library')}
              className="flex items-center gap-2 rounded-xl border border-white/10 bg-white/5 px-4 py-2.5 text-sm font-medium text-white backdrop-blur-sm transition hover:border-white/20 hover:bg-white/10"
            >
              <Heart className="h-4 w-4 text-emerald-400" />
              <span>
                {favourites.length} {favourites.length === 1 ? 'Favourite' : 'Favourites'}
              </span>
            </button>
            <button
              onClick={() => navigate('library')}
              className="flex items-center gap-2 rounded-xl border border-white/10 bg-white/5 px-4 py-2.5 text-sm font-medium text-white backdrop-blur-sm transition hover:border-white/20 hover:bg-white/10"
            >
              <ListMusic className="h-4 w-4 text-emerald-400" />
              <span>
                {playlists.length} {playlists.length === 1 ? 'Playlist' : 'Playlists'}
              </span>
            </button>
          </div>
        </div>
      </section>

      {history.length > 0 && (
        <section>
          <div className="mb-4 flex items-center justify-between">
            <h2 className="text-lg font-semibold text-white">Recently Played</h2>
            <button
              onClick={() => navigate('history')}
              className="text-xs font-medium text-zinc-400 hover:text-white"
            >
              See all
            </button>
          </div>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {history.slice(0, 3).map((track) => (
              <SongCard key={track.youtube_video_id} track={track} queueContext={history} />
            ))}
          </div>
        </section>
      )}

      <section>
        <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
          <div className="flex flex-wrap items-center gap-2">
            <h2 className="text-lg font-semibold text-white">
              {apiConfigured ? 'Suggested For You' : 'Recommended Discovery'}
            </h2>
            {activeLanguageLabels.map((lang) => (
              <span
                key={lang}
                className="rounded-full border border-white/10 bg-white/5 px-2.5 py-0.5 text-[11px] font-medium text-zinc-300"
              >
                {lang}
              </span>
            ))}
            {loading && <Loader2 className="h-4 w-4 animate-spin text-emerald-400" />}
          </div>
          <button
            onClick={() => navigate('settings')}
            className="text-xs font-medium text-zinc-400 hover:text-white"
          >
            Edit preferences
          </button>
        </div>
        {discoveryTracks.length === 0 ? (
          <div className="flex flex-col items-center justify-center rounded-2xl border border-dashed border-white/10 py-14 text-center">
            <Music className="mb-3 h-9 w-9 text-zinc-600" />
            <p className="text-sm font-medium text-zinc-300">No songs loaded yet</p>
            <p className="mt-1 text-xs text-zinc-500">
              Use the search bar above to find songs and add them to your playlists.
            </p>
          </div>
        ) : (
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {discoveryTracks.map((track) => (
              <SongCard
                key={track.youtube_video_id}
                track={track}
                queueContext={discoveryTracks}
              />
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
