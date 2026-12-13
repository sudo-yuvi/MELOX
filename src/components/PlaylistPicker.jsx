import React, { useEffect, useRef, useState } from 'react';
import { Check, ListPlus, Plus } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';

export default function PlaylistPicker({ track, align = 'right', direction = 'down' }) {
  const { playlists, addToPlaylist, removeFromPlaylist, createPlaylist } = usePlayer();
  const [open, setOpen] = useState(false);
  const [newName, setNewName] = useState('');
  const wrapperRef = useRef(null);

  useEffect(() => {
    if (!open) return;
    const handleOutside = (e) => {
      if (wrapperRef.current && !wrapperRef.current.contains(e.target)) {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    return () => document.removeEventListener('mousedown', handleOutside);
  }, [open]);

  if (!track) return null;

  const handleTogglePlaylist = (pl) => {
    const inPlaylist = pl.items.some((t) => t.youtube_video_id === track.youtube_video_id);
    if (inPlaylist) {
      removeFromPlaylist(pl.id, track.youtube_video_id);
    } else {
      addToPlaylist(pl.id, track);
    }
  };

  const handleCreateAndAdd = (e) => {
    e.preventDefault();
    if (!newName.trim()) return;
    const created = createPlaylist(newName);
    setNewName('');
    if (created) {
      addToPlaylist(created.id, track);
    }
  };

  const posClasses = [
    direction === 'up' ? 'bottom-full mb-2' : 'top-full mt-1.5',
    align === 'left' ? 'left-0' : 'right-0',
  ].join(' ');

  return (
    <div ref={wrapperRef} className="relative">
      <button
        type="button"
        onClick={() => setOpen((prev) => !prev)}
        title="Add to playlist"
        aria-label="Add to playlist"
        className={`rounded-md p-1.5 transition ${
          open
            ? 'bg-white/10 text-emerald-400'
            : 'text-zinc-400 hover:bg-white/10 hover:text-white'
        }`}
      >
        <ListPlus className="h-4 w-4" />
      </button>

      {open && (
        <div
          className={`absolute z-40 w-56 rounded-xl border border-white/15 bg-zinc-900 p-2 shadow-2xl ${posClasses}`}
        >
          <p className="px-2 py-1 text-[11px] font-semibold uppercase tracking-wider text-zinc-400">
            Add to playlist
          </p>

          <div className="mt-1 max-h-44 space-y-0.5 overflow-y-auto">
            {playlists.length === 0 ? (
              <p className="px-2 py-2 text-xs text-zinc-500">No playlists yet</p>
            ) : (
              playlists.map((pl) => {
                const isAdded = pl.items.some(
                  (t) => t.youtube_video_id === track.youtube_video_id
                );
                return (
                  <button
                    key={pl.id}
                    type="button"
                    onClick={() => handleTogglePlaylist(pl)}
                    className={`flex w-full items-center justify-between gap-2 rounded-lg px-2.5 py-1.5 text-left text-xs transition ${
                      isAdded
                        ? 'bg-emerald-500/15 text-emerald-200'
                        : 'text-zinc-200 hover:bg-white/10'
                    }`}
                  >
                    <span className="truncate">{pl.name}</span>
                    {isAdded && <Check className="h-3.5 w-3.5 shrink-0 text-emerald-400" />}
                  </button>
                );
              })
            )}
          </div>

          <form
            onSubmit={handleCreateAndAdd}
            className="mt-2 flex items-center gap-1 border-t border-white/10 pt-2"
          >
            <input
              type="text"
              value={newName}
              onChange={(e) => setNewName(e.target.value)}
              placeholder="New playlist..."
              className="min-w-0 flex-1 rounded-lg border border-white/10 bg-zinc-950 px-2.5 py-1 text-xs text-white placeholder-zinc-500 focus:border-emerald-500 focus:outline-none"
            />
            <button
              type="submit"
              title="Create and add"
              className="rounded-lg bg-emerald-500 p-1.5 text-zinc-950 transition hover:bg-emerald-400"
            >
              <Plus className="h-3.5 w-3.5" />
            </button>
          </form>
        </div>
      )}
    </div>
  );
}
