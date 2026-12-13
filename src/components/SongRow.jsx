import React from 'react';
import { Heart, Pause, Play, Trash2 } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import PlaylistPicker from './PlaylistPicker';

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
  } = usePlayer();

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
      onClick={handlePlay}
      className={`group relative flex cursor-pointer items-center justify-between gap-4 rounded-lg px-3 py-2.5 transition ${
        isCurrent ? 'bg-white/10' : 'hover:bg-white/5'
      }`}
    >
      <div className="flex min-w-0 flex-1 items-center gap-3">
        <button
          onClick={(e) => {
            e.stopPropagation();
            handlePlay();
          }}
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
            className={`truncate text-sm font-medium ${
              isCurrent ? 'text-emerald-400' : 'text-white'
            }`}
          >
            {track.title}
          </p>
          <p className="truncate text-xs text-zinc-400">{track.channel_title}</p>
        </div>
      </div>

      <div
        onClick={(e) => e.stopPropagation()}
        className="flex items-center gap-2"
      >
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

        <PlaylistPicker track={track} align="right" direction="down" />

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
