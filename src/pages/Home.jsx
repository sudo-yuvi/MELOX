import React from 'react';
import { Heart, ListMusic, Sparkles } from 'lucide-react';
import { SAMPLE_TRACKS } from '../data/mockTracks';
import { usePlayer } from '../context/PlayerContext';
import SongCard from '../components/SongCard';

export default function Home() {
  const { history, playlists, favourites, navigate } = usePlayer();

  return (
    <div className="space-y-8">
      <section className="rounded-2xl border border-emerald-500/20 bg-gradient-to-br from-emerald-950/60 via-zinc-900 to-zinc-950 p-6">
        <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
          <div>
            <div className="mb-2 inline-flex items-center gap-1.5 rounded-full bg-emerald-500/15 px-3 py-1 text-xs font-medium text-emerald-300">
              <Sparkles className="h-3.5 w-3.5" />
              <span>Welcome to MELOX</span>
            </div>
            <h1 className="text-2xl font-bold tracking-tight text-white">
              Discover, queue, and organize your music
            </h1>
            <p className="mt-1 text-sm text-zinc-400">
              Powered by official YouTube playback with local playlists and listening history.
            </p>
          </div>

          <div className="flex flex-wrap gap-3">
            <button
              onClick={() => navigate('library')}
              className="flex items-center gap-2 rounded-xl border border-white/10 bg-white/5 px-4 py-2.5 text-sm font-medium text-white transition hover:bg-white/10"
            >
              <Heart className="h-4 w-4 text-emerald-400" />
              <span>{favourites.length} Favourites</span>
            </button>
            <button
              onClick={() => navigate('library')}
              className="flex items-center gap-2 rounded-xl border border-white/10 bg-white/5 px-4 py-2.5 text-sm font-medium text-white transition hover:bg-white/10"
            >
              <ListMusic className="h-4 w-4 text-emerald-400" />
              <span>{playlists.length} Playlists</span>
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
        <div className="mb-4 flex items-center justify-between">
          <h2 className="text-lg font-semibold text-white">Recommended Discovery</h2>
          <button
            onClick={() => navigate('search')}
            className="text-xs font-medium text-zinc-400 hover:text-white"
          >
            Search YouTube
          </button>
        </div>
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {SAMPLE_TRACKS.map((track) => (
            <SongCard
              key={track.youtube_video_id}
              track={track}
              queueContext={SAMPLE_TRACKS}
            />
          ))}
        </div>
      </section>
    </div>
  );
}
