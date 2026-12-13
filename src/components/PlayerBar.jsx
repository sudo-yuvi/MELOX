import React from 'react';
import {
  Heart,
  Pause,
  Play,
  SkipBack,
  SkipForward,
  Volume2,
  VolumeX,
} from 'lucide-react';
import { usePlayer } from '../context/PlayerContext';

export default function PlayerBar() {
  const {
    currentTrack,
    isPlaying,
    togglePlay,
    playNext,
    playPrevious,
    volume,
    setVolume,
    isMuted,
    setIsMuted,
    progress,
    setProgress,
    isFavourite,
    toggleFavourite,
  } = usePlayer();

  const liked = currentTrack ? isFavourite(currentTrack.youtube_video_id) : false;

  return (
    <footer className="flex h-22 shrink-0 items-center justify-between gap-6 border-t border-white/10 bg-[#0b0b0f] px-6">
      <div className="flex w-72 min-w-0 items-center gap-3">
        {currentTrack ? (
          <>
            <img
              src={currentTrack.thumbnail_url}
              alt={currentTrack.title}
              className="h-12 w-16 shrink-0 rounded-md object-cover shadow"
            />
            <div className="min-w-0 flex-1">
              <p className="truncate text-sm font-semibold text-white">{currentTrack.title}</p>
              <p className="truncate text-xs text-zinc-400">{currentTrack.channel_title}</p>
            </div>
            <button
              onClick={() => toggleFavourite(currentTrack)}
              aria-label="Toggle favourite"
              className={`rounded-md p-1.5 transition ${
                liked ? 'text-emerald-400' : 'text-zinc-400 hover:text-white'
              }`}
            >
              <Heart className={`h-4 w-4 ${liked ? 'fill-current' : ''}`} />
            </button>
          </>
        ) : (
          <p className="text-xs text-zinc-500">Select a song to start playing</p>
        )}
      </div>

      <div className="flex max-w-xl flex-1 flex-col items-center gap-1.5">
        <div className="flex items-center gap-4">
          <button
            onClick={playPrevious}
            aria-label="Previous track"
            className="rounded-full p-1.5 text-zinc-400 transition hover:bg-white/10 hover:text-white"
          >
            <SkipBack className="h-4 w-4 fill-current" />
          </button>

          <button
            onClick={togglePlay}
            aria-label={isPlaying ? 'Pause' : 'Play'}
            className="flex h-9 w-9 items-center justify-center rounded-full bg-white text-zinc-950 transition hover:scale-105"
          >
            {isPlaying ? (
              <Pause className="h-4 w-4 fill-current" />
            ) : (
              <Play className="ml-0.5 h-4 w-4 fill-current" />
            )}
          </button>

          <button
            onClick={playNext}
            aria-label="Next track"
            className="rounded-full p-1.5 text-zinc-400 transition hover:bg-white/10 hover:text-white"
          >
            <SkipForward className="h-4 w-4 fill-current" />
          </button>
        </div>

        <div className="flex w-full items-center gap-2.5">
          <span className="w-9 text-right text-[11px] tabular-nums text-zinc-500">
            0:{String(Math.floor((progress / 100) * 59)).padStart(2, '0')}
          </span>
          <input
            type="range"
            min={0}
            max={100}
            value={progress}
            onChange={(e) => setProgress(Number(e.target.value))}
            aria-label="Playback progress"
            className="h-1 flex-1 cursor-pointer accent-emerald-500"
          />
          <span className="w-9 text-[11px] tabular-nums text-zinc-500">
            {currentTrack?.duration || '0:00'}
          </span>
        </div>
      </div>

      <div className="hidden w-48 items-center justify-end gap-2.5 md:flex">
        <button
          onClick={() => setIsMuted((prev) => !prev)}
          aria-label={isMuted ? 'Unmute' : 'Mute'}
          className="rounded-md p-1.5 text-zinc-400 transition hover:bg-white/10 hover:text-white"
        >
          {isMuted || volume === 0 ? (
            <VolumeX className="h-4 w-4" />
          ) : (
            <Volume2 className="h-4 w-4" />
          )}
        </button>
        <input
          type="range"
          min={0}
          max={100}
          value={isMuted ? 0 : volume}
          onChange={(e) => {
            setIsMuted(false);
            setVolume(Number(e.target.value));
          }}
          aria-label="Volume"
          className="h-1 w-24 cursor-pointer accent-emerald-500"
        />
      </div>
    </footer>
  );
}
