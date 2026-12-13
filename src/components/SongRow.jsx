import React, { useState } from 'react';
import { Heart, ListPlus, Pause, Play, Trash2 } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';

export default function SongRow({
  track,
  index,
  queueContext,
  onRemove,
  removeLabel = 'Remove',
}) {
  const {
    currentTrack,
    isPlaying,
    playTrack,
    togglePlay,
    isFavourite,
    toggleFavourite,
    playlists,
    addToPlaylist,
  } = usePlayer();

  const [showPlaylistMenu, setShowPlaylistMenu] = useState(false);

  const isCurrent = currentTrack?.youtube_video_id === track.youtube_video_id;
  const isTrackPlaying = isCurrent && isPlaying;
  const liked = isFavourite(track.youtube_video_id);

  const handlePlay = () => {
    if (isCurrent) {
      togglePlay();
    } else {
      playTrack(track, queueContext);
    }
  };

  return (
    <div
      className={`group relative flex items-center justify-between gap-4 rounded-lg px-3 py-2.5 transition ${
        isCurrent ? 'bg-white/10' : 'hover:bg-white/5'
      }`}
    >
      <div className="flex min-w-0 flex-1 items-center gap-3">
        <button
          onClick={handlePlay}
          className="flex h-8 w-8 shrink-0 items-center justify-center rounded-md text-xs font-medium text-zinc-400 hover:bg-white/10 hover:text-white"
        >
          {isTrackPlaying ? (
            <Pause className="h-4 w-4 text-emerald-400" />
          ) : (
            <>
              <span className="group-hover:hidden">{index + 1}</span>
              <Play className="hidden h-4 w-4 fill-current group-hover:block" />
            </>
          )}
        </button>

        <img
          src={track.thumbnail_url}
          alt={track.title}
          className="h-10 w-14 shrink-0 rounded object-cover"
          loading="lazy"
        />

        <div className="min-w-0 flex-1">
          <p
            onClick={handlePlay}
            className={`cursor-pointer truncate text-sm font-medium ${
              isCurrent ? 'text-emerald-400' : 'text-white'
            }`}
          >
            {track.title}
          </p>
          <p className="truncate text-xs text-zinc-400">{track.channel_title}</p>
        </div>
      </div>

      <div className="flex items-center gap-2">
        <span className="hidden text-xs text-zinc-500 sm:inline">{track.duration || '—'}</span>

        <button
          onClick={() => toggleFavourite(track)}
          title={liked ? 'Remove from favourites' : 'Add to favourites'}
          className={`rounded-md p-1.5 transition ${
            liked ? 'text-emerald-400' : 'text-zinc-400 hover:bg-white/10 hover:text-white'
          }`}
        >
          <Heart className={`h-4 w-4 ${liked ? 'fill-current' : ''}`} />
        </button>

        <div className="relative">
          <button
            onClick={() => setShowPlaylistMenu((prev) => !prev)}
            title="Add to playlist"
            className="rounded-md p-1.5 text-zinc-400 transition hover:bg-white/10 hover:text-white"
          >
            <ListPlus className="h-4 w-4" />
          </button>

          {showPlaylistMenu && (
            <div className="absolute right-0 z-20 mt-1 w-48 rounded-lg border border-white/10 bg-zinc-900 p-1.5 shadow-xl">
              <p className="px-2 py-1 text-[11px] font-semibold uppercase tracking-wider text-zinc-500">
                Add to playlist
              </p>
              {playlists.length === 0 ? (
                <p className="px-2 py-1.5 text-xs text-zinc-400">No playlists yet</p>
              ) : (
                playlists.map((pl) => (
                  <button
                    key={pl.id}
                    onClick={() => {
                      addToPlaylist(pl.id, track);
                      setShowPlaylistMenu(false);
                    }}
                    className="block w-full truncate rounded px-2 py-1.5 text-left text-xs text-zinc-200 hover:bg-white/10"
                  >
                    {pl.name}
                  </button>
                ))
              )}
            </div>
          )}
        </div>

        {onRemove && (
          <button
            onClick={onRemove}
            title={removeLabel}
            className="rounded-md p-1.5 text-zinc-500 transition hover:bg-red-500/10 hover:text-red-400"
          >
            <Trash2 className="h-4 w-4" />
          </button>
        )}
      </div>
    </div>
  );
}
