import React from 'react';
import { Heart, Pause, Play } from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';
import PlaylistPicker from './PlaylistPicker';

export default function SongCard({ track, queueContext }) {
  const { currentTrack, isPlaying, playTrack, togglePlay, isFavourite, toggleFavourite } =
    usePlayer();

  const isCurrent = currentTrack?.youtube_video_id === track.youtube_video_id;
  const isTrackPlaying = isCurrent && isPlaying;
  const liked = isFavourite(track.youtube_video_id);

  const handlePlayClick = () => {
    if (isCurrent) {
      togglePlay();
    } else {
      playTrack(track, queueContext);
    }
  };

  return (
    <div
      onClick={handlePlayClick}
      className="group flex cursor-pointer flex-col rounded-2xl border border-white/5 bg-zinc-900/60 p-3.5 transition duration-200 hover:-translate-y-0.5 hover:border-white/15 hover:bg-zinc-900 hover:shadow-xl hover:shadow-black/40"
    >
      <div className="relative mb-3 aspect-video w-full overflow-hidden rounded-xl bg-zinc-800">
        <img
          src={track.thumbnail_url}
          alt={track.title}
          className="h-full w-full object-cover transition duration-300 group-hover:scale-105"
          loading="lazy"
        />
        <span className="absolute bottom-2 left-2 rounded-md bg-black/75 px-2 py-0.5 text-[11px] font-medium text-zinc-200 backdrop-blur-sm">
          {track.duration || 'YouTube'}
        </span>
        <button
          onClick={(e) => {
            e.stopPropagation();
            handlePlayClick();
          }}
          aria-label={isTrackPlaying ? 'Pause' : 'Play'}
          className={`absolute right-2.5 bottom-2.5 flex h-10 w-10 items-center justify-center rounded-full bg-emerald-500 text-zinc-950 shadow-lg shadow-black/40 transition-all hover:scale-105 hover:bg-emerald-400 ${
            isTrackPlaying ? 'opacity-100' : 'translate-y-1 opacity-0 group-hover:translate-y-0 group-hover:opacity-100'
          }`}
        >
          {isTrackPlaying ? (
            <Pause className="h-4 w-4 fill-current" />
          ) : (
            <Play className="ml-0.5 h-4 w-4 fill-current" />
          )}
        </button>
      </div>

      <div className="flex items-start justify-between gap-2">
        <div className="min-w-0">
          <h3
            className={`truncate text-sm font-semibold ${
              isCurrent ? 'text-emerald-400' : 'text-white'
            }`}
            title={track.title}
          >
            {track.title}
          </h3>
          <p className="mt-0.5 truncate text-xs text-zinc-400">{track.channel_title}</p>
        </div>

        <div
          onClick={(e) => e.stopPropagation()}
          className="flex shrink-0 items-center gap-0.5"
        >
          <button
            onClick={() => toggleFavourite(track)}
            aria-label={liked ? 'Remove from favourites' : 'Add to favourites'}
            className={`rounded-md p-1.5 transition ${
              liked ? 'text-emerald-400' : 'text-zinc-500 hover:bg-white/10 hover:text-zinc-200'
            }`}
          >
            <Heart className={`h-4 w-4 ${liked ? 'fill-current' : ''}`} />
          </button>
          <PlaylistPicker track={track} align="right" direction="up" />
        </div>
      </div>
    </div>
  );
}
