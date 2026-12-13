import React, { useState } from 'react';
import { ArrowLeft, Check, Edit2, ListMusic, Play, Trash2 } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import SongRow from '../components/SongRow';

export default function Playlist() {
  const {
    playlists,
    selectedPlaylistId,
    navigate,
    playTrack,
    renamePlaylist,
    deletePlaylist,
    removeFromPlaylist,
  } = usePlayer();

  const playlist = playlists.find((pl) => pl.id === selectedPlaylistId);
  const [isEditing, setIsEditing] = useState(false);
  const [draftName, setDraftName] = useState(playlist?.name || '');

  if (!playlist) {
    return (
      <div className="space-y-4">
        <button
          onClick={() => navigate('library')}
          className="flex items-center gap-2 text-sm text-zinc-400 hover:text-white"
        >
          <ArrowLeft className="h-4 w-4" />
          <span>Back to Library</span>
        </button>
        <p className="text-sm text-zinc-400">Playlist not found.</p>
      </div>
    );
  }

  const handleRename = (e) => {
    e.preventDefault();
    if (!draftName.trim()) return;
    renamePlaylist(playlist.id, draftName);
    setIsEditing(false);
  };

  return (
    <div className="space-y-6">
      <button
        onClick={() => navigate('library')}
        className="flex items-center gap-2 text-sm text-zinc-400 transition hover:text-white"
      >
        <ArrowLeft className="h-4 w-4" />
        <span>Back to Library</span>
      </button>

      <div className="flex flex-col justify-between gap-4 rounded-2xl border border-white/10 bg-zinc-900/60 p-6 sm:flex-row sm:items-center">
        <div className="flex items-center gap-4">
          <div className="flex h-16 w-16 items-center justify-center rounded-xl bg-emerald-500/15 text-emerald-400">
            <ListMusic className="h-8 w-8" />
          </div>
          <div>
            {isEditing ? (
              <form onSubmit={handleRename} className="flex items-center gap-2">
                <input
                  type="text"
                  value={draftName}
                  onChange={(e) => setDraftName(e.target.value)}
                  autoFocus
                  className="rounded-lg border border-white/15 bg-zinc-950 px-3 py-1 text-lg font-bold text-white focus:border-emerald-500 focus:outline-none"
                />
                <button
                  type="submit"
                  className="rounded-lg bg-emerald-500 p-1.5 text-zinc-950 hover:bg-emerald-400"
                >
                  <Check className="h-4 w-4" />
                </button>
              </form>
            ) : (
              <div className="flex items-center gap-2">
                <h1 className="text-2xl font-bold text-white">{playlist.name}</h1>
                <button
                  onClick={() => {
                    setDraftName(playlist.name);
                    setIsEditing(true);
                  }}
                  title="Rename playlist"
                  className="rounded p-1 text-zinc-400 hover:bg-white/10 hover:text-white"
                >
                  <Edit2 className="h-4 w-4" />
                </button>
              </div>
            )}
            <p className="mt-1 text-sm text-zinc-400">{playlist.items.length} songs</p>
          </div>
        </div>

        <div className="flex items-center gap-2">
          {playlist.items.length > 0 && (
            <button
              onClick={() => playTrack(playlist.items[0], playlist.items)}
              className="flex items-center gap-2 rounded-full bg-emerald-500 px-5 py-2.5 text-sm font-semibold text-zinc-950 transition hover:bg-emerald-400"
            >
              <Play className="h-4 w-4 fill-current" />
              <span>Play All</span>
            </button>
          )}
          <button
            onClick={() => deletePlaylist(playlist.id)}
            className="flex items-center gap-1.5 rounded-full border border-red-500/20 bg-red-500/10 px-4 py-2.5 text-sm font-medium text-red-300 transition hover:bg-red-500/20"
          >
            <Trash2 className="h-4 w-4" />
            <span>Delete</span>
          </button>
        </div>
      </div>

      {playlist.items.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-white/10 py-12 text-center text-sm text-zinc-500">
          This playlist is empty. Use the &ldquo;Add to playlist&rdquo; button on any track.
        </div>
      ) : (
        <div className="space-y-1 rounded-2xl border border-white/10 bg-zinc-900/40 p-2">
          {playlist.items.map((track, idx) => (
            <SongRow
              key={track.youtube_video_id}
              track={track}
              index={idx}
              queueContext={playlist.items}
              onRemove={() => removeFromPlaylist(playlist.id, track.youtube_video_id)}
              removeLabel="Remove from playlist"
            />
          ))}
        </div>
      )}
    </div>
  );
}
