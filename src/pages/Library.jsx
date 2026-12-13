import React, { useState } from 'react';
import { Heart, ListMusic, Plus, Trash2 } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import SongRow from '../components/SongRow';

export default function Library() {
  const { favourites, playlists, createPlaylist, deletePlaylist, navigate } = usePlayer();
  const [name, setName] = useState('');

  const handleCreate = (e) => {
    e.preventDefault();
    if (!name.trim()) return;
    createPlaylist(name);
    setName('');
  };

  return (
    <div className="space-y-8">
      <section>
        <div className="mb-4 flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
          <div>
            <h1 className="text-xl font-bold text-white">Your Playlists</h1>
            <p className="text-sm text-zinc-400">Organize your favourite YouTube music tracks.</p>
          </div>

          <form onSubmit={handleCreate} className="flex gap-2">
            <input
              type="text"
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="New playlist name..."
              className="rounded-lg border border-white/10 bg-zinc-900 px-3 py-2 text-sm text-white placeholder-zinc-500 focus:border-emerald-500 focus:outline-none"
            />
            <button
              type="submit"
              className="flex items-center gap-1.5 rounded-lg bg-emerald-500 px-4 py-2 text-sm font-semibold text-zinc-950 transition hover:bg-emerald-400"
            >
              <Plus className="h-4 w-4" />
              <span>Create</span>
            </button>
          </form>
        </div>

        {playlists.length === 0 ? (
          <div className="rounded-2xl border border-dashed border-white/10 py-10 text-center text-sm text-zinc-500">
            No playlists yet. Create your first playlist above.
          </div>
        ) : (
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {playlists.map((pl) => (
              <div
                key={pl.id}
                className="group flex items-center justify-between rounded-xl border border-white/10 bg-zinc-900/60 p-4 transition hover:border-white/20 hover:bg-zinc-900"
              >
                <button
                  onClick={() => navigate('playlist', pl.id)}
                  className="flex min-w-0 flex-1 items-center gap-3 text-left"
                >
                  <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-lg bg-emerald-500/15 text-emerald-400">
                    <ListMusic className="h-5 w-5" />
                  </div>
                  <div className="min-w-0">
                    <h3 className="truncate text-sm font-semibold text-white">{pl.name}</h3>
                    <p className="text-xs text-zinc-400">{pl.items.length} songs</p>
                  </div>
                </button>

                <button
                  onClick={() => deletePlaylist(pl.id)}
                  title="Delete playlist"
                  className="rounded-md p-2 text-zinc-500 opacity-0 transition group-hover:opacity-100 hover:bg-red-500/10 hover:text-red-400"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            ))}
          </div>
        )}
      </section>

      <section>
        <div className="mb-3 flex items-center gap-2">
          <Heart className="h-5 w-5 text-emerald-400" />
          <h2 className="text-lg font-semibold text-white">Liked Songs ({favourites.length})</h2>
        </div>

        {favourites.length === 0 ? (
          <div className="rounded-2xl border border-dashed border-white/10 py-10 text-center text-sm text-zinc-500">
            Click the heart icon on any song to save it here.
          </div>
        ) : (
          <div className="space-y-1 rounded-2xl border border-white/10 bg-zinc-900/40 p-2">
            {favourites.map((track, idx) => (
              <SongRow
                key={track.youtube_video_id}
                track={track}
                index={idx}
                queueContext={favourites}
              />
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
